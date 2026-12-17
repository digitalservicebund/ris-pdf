package de.bund.digitalservice.ris.pdf.work;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnit;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import lombok.CustomLog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Durable work queue for PDF creation. Coalesces triggers of not yet started jobs, hands out jobs
 * to workers and tracks their lifecycle. Designed for a single service instance.
 */
@Service
@CustomLog
public class PdfWorkQueue {

  private static final int MAX_ATTEMPTS = 20;

  private final PdfWorkRepository repository;
  private final RetryPolicy retryPolicy;
  private final Clock clock;
  private final PdfProperties properties;
  private final TransactionTemplate transactionTemplate;
  private final ReentrantLock claimLock = new ReentrantLock();

  /**
   * Creates the queue.
   *
   * @param repository job persistence
   * @param retryPolicy retry decisions
   * @param clock time source
   * @param properties service configuration
   * @param transactionTemplate used to run the claim in its own transaction
   */
  public PdfWorkQueue(
      PdfWorkRepository repository,
      RetryPolicy retryPolicy,
      Clock clock,
      PdfProperties properties,
      TransactionTemplate transactionTemplate) {
    this.repository = repository;
    this.retryPolicy = retryPolicy;
    this.clock = clock;
    this.properties = properties;
    this.transactionTemplate = transactionTemplate;
  }

  /**
   * Requests a PDF for a documentation unit. A still pending job for the unit absorbs the request;
   * if the job already started, finished or failed, a new pending job is created. Re-reading the
   * same changelog does not create further jobs.
   *
   * @param documentationUnit unit to render
   * @param inputEventKey key of the changelog that requests the PDF
   */
  @Transactional
  public void enqueue(DocumentationUnit documentationUnit, String inputEventKey) {
    Bucket bucket = documentationUnit.bucket();
    String sourceKey = documentationUnit.sourceXmlKey();
    if (repository.existsByBucketNameAndPrefixAndSourceXmlKeyAndLastInputEventKey(
        bucket.name(), bucket.prefix(), sourceKey, inputEventKey)) {
      log.atDebug("work.pdf-work-queue.duplicate-changelog-ignored")
          .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
          .addMdcArgument(LoggingKeys.SOURCE_KEY, sourceKey)
          .addMdcArgument(LoggingKeys.CHANGELOG_KEY, inputEventKey)
          .log("Ignoring already processed changelog {} for document {}.");
      return;
    }
    Instant now = clock.instant();
    int merged =
        repository.coalescePending(
            bucket.name(), bucket.prefix(), sourceKey, inputEventKey, now, PdfWorkStatus.PENDING);
    if (merged == 0) {
      PdfWork work = PdfWork.pending(bucket, sourceKey, inputEventKey, now);
      repository.save(work);
      log.atDebug("work.pdf-work-queue.enqueued")
          .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
          .addMdcArgument(LoggingKeys.SOURCE_KEY, sourceKey)
          .addMdcArgument(LoggingKeys.CHANGELOG_KEY, inputEventKey)
          .addMdcArgument(LoggingKeys.WORK_ID, work.getId())
          .log("Queued document {} from changelog {} as work {}.");
    } else {
      log.atDebug("work.pdf-work-queue.pending-work-coalesced")
          .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
          .addMdcArgument(LoggingKeys.SOURCE_KEY, sourceKey)
          .addMdcArgument(LoggingKeys.CHANGELOG_KEY, inputEventKey)
          .log("Merged changelog {} into pending work for document {}.");
    }
  }

  /**
   * Claims a due pending job before attempting expired processing leases. Expired leases that have
   * reached the maximum number of attempts are failed.
   *
   * @return the claimed job, or empty if no job is due
   */
  public Optional<PdfWork> claimNext() {
    claimLock.lock();
    try {
      return transactionTemplate.execute(_ -> claimDue());
    } finally {
      claimLock.unlock();
    }
  }

  private Optional<PdfWork> claimDue() {
    Instant now = clock.instant();
    Optional<PdfWork> duePending = repository.lockNextDuePending(now);
    if (duePending.isPresent()) {
      startAttempt(duePending.get(), now);
      return duePending;
    }

    Optional<PdfWork> expiredProcessing;
    while ((expiredProcessing = repository.lockNextExpiredProcessing(now)).isPresent()) {
      PdfWork work = expiredProcessing.get();
      if (work.getAttemptCount() < MAX_ATTEMPTS) {
        startAttempt(work, now);
        return Optional.of(work);
      }
      failExhaustedAttempts(work, now);
    }
    return Optional.empty();
  }

  private void startAttempt(PdfWork work, Instant now) {
    work.startAttempt(now, now.plus(properties.leaseDuration()));
    repository.save(work);
    log.atDebug("work.pdf-work-queue.attempt-started")
        .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
        .addMdcArgument(LoggingKeys.ATTEMPT_COUNT, work.getAttemptCount())
        .addMdcArgument(LoggingKeys.WORK_ID, work.getId())
        .addMdcArgument(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
        .log("Started attempt {} for work {} and document {}.");
  }

  private void failExhaustedAttempts(PdfWork work, Instant now) {
    String error =
        "Not finished after %d attempts. This was the maximum number of attempts. No error occurred."
            .formatted(work.getAttemptCount());
    work.markFailed(error, now);
    repository.save(work);
    log.atWarn("work.pdf-work-queue.document-failed")
        .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
        .addKeyValue(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
        .addKeyValue(LoggingKeys.WORK_ID, work.getId())
        .addMdcArgument(LoggingKeys.ATTEMPT_COUNT, work.getAttemptCount())
        .log(
            "PDF work finally failed after {} attempts because it exhausted the possible attempts. No error occurred.");
  }

  /**
   * Records a successful PDF upload; the job now waits for its PDF changelog.
   *
   * @param id job id
   * @param htmlFingerprint fingerprint of the rendered HTML
   */
  @Transactional
  public void markUploaded(UUID id, String htmlFingerprint) {
    load(id).markUploaded(clock.instant(), htmlFingerprint);
  }

  /**
   * Completes a job whose existing PDF already represents the same rendered content.
   *
   * @param id job id
   * @param htmlFingerprint fingerprint of the rendered HTML
   */
  @Transactional
  public void markSkippedUnchanged(UUID id, String htmlFingerprint) {
    load(id).markSkippedUnchanged(htmlFingerprint, clock.instant());
  }

  /**
   * Finds the last fingerprint recorded for a document.
   *
   * @param bucket bucket containing the document
   * @param sourceXmlKey full source XML key
   * @return last recorded fingerprint, if any
   */
  @Transactional(readOnly = true)
  public Optional<String> latestHtmlFingerprint(Bucket bucket, String sourceXmlKey) {
    return repository.findLatestHtmlFingerprint(bucket.name(), bucket.prefix(), sourceXmlKey);
  }

  /**
   * Finishes a job whose source file disappeared, without retry.
   *
   * @param id job id
   */
  @Transactional
  public void markSourceMissing(UUID id) {
    load(id).markSourceMissing(clock.instant());
  }

  /**
   * Handles a failed attempt: schedules a retry or, when exhausted or when a newer pending job of
   * the same document already exists, finally fails the job.
   *
   * @param id job id
   * @param error the failure
   */
  @Transactional
  public void markFailed(UUID id, Throwable error) {
    PdfWork work = load(id);
    Instant now = clock.instant();
    String message = String.valueOf(error);
    Optional<Instant> next = retryPolicy.nextAttempt(work.getAttemptCount(), now);
    boolean superseded =
        repository.existsByBucketNameAndPrefixAndSourceXmlKeyAndStatus(
            work.getBucketName(), work.getPrefix(), work.getSourceXmlKey(), PdfWorkStatus.PENDING);
    if (next.isPresent() && !superseded) {
      work.scheduleRetry(message, next.get(), now);
    } else {
      work.markFailed(message, now);
      log.atWarn("work.pdf-work-queue.document-failed")
          .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
          .addKeyValue(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
          .addKeyValue(LoggingKeys.WORK_ID, work.getId())
          .addMdcArgument(LoggingKeys.ATTEMPT_COUNT, work.getAttemptCount())
          .log("PDF creation finally failed after {} attempts.");
    }
  }

  /**
   * Lists uploaded PDFs of a bucket that wait for publication in a PDF changelog.
   *
   * @param bucket bucket to look up
   * @return jobs in status {@code PDF_UPLOADED}
   */
  @Transactional(readOnly = true)
  public List<PdfWork> findUploaded(Bucket bucket) {
    return repository.findByBucketNameAndPrefixAndStatus(
        bucket.name(), bucket.prefix(), PdfWorkStatus.PDF_UPLOADED);
  }

  /**
   * Whether the bucket still has due or running jobs. Pending retries in the future do not count.
   *
   * @param bucket bucket to look up
   * @return true if work is due or running
   */
  @Transactional(readOnly = true)
  public boolean hasOpenWork(Bucket bucket) {
    return repository.hasOpenWork(
        bucket.name(),
        bucket.prefix(),
        clock.instant(),
        PdfWorkStatus.PENDING,
        PdfWorkStatus.PROCESSING);
  }

  /**
   * Completes jobs whose PDF paths were published in a PDF changelog.
   *
   * @param ids job ids
   */
  @Transactional
  public void markDone(Collection<UUID> ids) {
    Instant now = clock.instant();
    repository.findAllById(ids).forEach(work -> work.markDone(now));
  }

  private PdfWork load(UUID id) {
    return repository
        .findById(id)
        .orElseThrow(() -> new RisException("Unknown PDF work item " + id));
  }
}
