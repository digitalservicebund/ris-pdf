package de.bund.digitalservice.ris.pdf.publish;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.CustomLog;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Publishes the paths of uploaded PDFs as {@code -pdf} changelog. */
@Component
@CustomLog
public class PdfChangelogPublisher {

  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

  private final BucketRegistry registry;
  private final PdfWorkQueue queue;
  private final PublicationStorageFactory storageFactory;
  private final Clock clock;
  private final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * Creates the publisher.
   *
   * @param registry configured buckets
   * @param queue job queue
   * @param storageFactory access to the buckets
   * @param clock time source for the changelog name
   */
  public PdfChangelogPublisher(
      BucketRegistry registry,
      PdfWorkQueue queue,
      PublicationStorageFactory storageFactory,
      Clock clock) {
    this.registry = registry;
    this.queue = queue;
    this.storageFactory = storageFactory;
    this.clock = clock;
  }

  /**
   * Publishes waiting PDF paths of all buckets. A failure in one bucket is logged and does not stop
   * the others; the paths stay waiting for the next run.
   */
  @Scheduled(fixedDelayString = "${ris.pdf.pdf-changelog-interval:5m}")
  public void flushAll() {
    for (Bucket bucket : registry.activeBuckets()) {
      try {
        flush(bucket);
      } catch (RisException e) {
        log.atError("publish.pdf-changelog-publisher.flush-failed")
            .addMdcArgument(LoggingKeys.BUCKET_NAME, bucket.name())
            .setCauseArgument(e)
            .log("Publishing the PDF changelog of bucket {} failed: {}");
      }
    }
  }

  /**
   * Writes one {@code -pdf} changelog with all uploaded PDFs of the bucket and completes their
   * jobs. If writing fails, the jobs stay uploaded and the PDFs are not rendered again.
   *
   * @param bucket bucket to publish
   * @throws RisException if the changelog cannot be written
   */
  public synchronized void flush(Bucket bucket) {
    List<PdfWork> uploaded = queue.findUploaded(bucket);
    if (uploaded.isEmpty()) {
      return;
    }
    OutputChangelog changelog = OutputChangelog.of(uploaded.stream().map(PdfWork::pdfKey).toList());
    String key = bucket.changelogPrefix() + TIMESTAMP.format(clock.instant()) + "-pdf.json";
    try {
      storageFactory
          .forBucket(bucket)
          .putChangelog(key, objectMapper.writeValueAsString(changelog));
    } catch (JsonProcessingException e) {
      throw new RisException("Cannot serialize PDF changelog", e);
    }
    queue.markDone(uploaded.stream().map(PdfWork::getId).toList());
    log.atInfo("publish.pdf-changelog-publisher.published")
        .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
        .addKeyValue(LoggingKeys.CHANGELOG_KEY, key)
        .addArgument(changelog.changed().size())
        .log("Published PDF changelog with {} PDFs.");
  }

  /**
   * Publishes immediately if the bucket has no due or running jobs left.
   *
   * @param bucket bucket to publish
   * @throws RisException if the changelog cannot be written
   */
  public void flushIfIdle(Bucket bucket) {
    if (!queue.hasOpenWork(bucket)) {
      flush(bucket);
    }
  }
}
