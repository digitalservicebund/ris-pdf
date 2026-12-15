package de.bund.digitalservice.ris.pdf.work;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One requested PDF creation. Finished rows are kept as history and never reused for later
 * requests.
 */
@Entity
@Table(name = "pdf_document_work")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PdfWork {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  private String bucketName;
  private String prefix;
  private String sourceXmlKey;

  @Enumerated(EnumType.STRING)
  private PdfWorkStatus status;

  private String lastInputEventKey;
  private int attemptCount;
  private Instant nextAttemptAt;
  private Instant leaseUntil;
  private String lastError;
  private String htmlFingerprint;
  private Instant createdAt;
  private Instant updatedAt;
  private Instant pdfUploadedAt;
  private Instant completedAt;

  /**
   * Creates a new pending job that is due immediately.
   *
   * @param bucket bucket containing the source
   * @param sourceXmlKey documentation unit XML key
   * @param inputEventKey changelog that triggered the job
   * @param now creation time
   * @return the new job
   */
  public static PdfWork pending(
      Bucket bucket, String sourceXmlKey, String inputEventKey, Instant now) {
    PdfWork work = new PdfWork();
    work.bucketName = bucket.name();
    work.prefix = bucket.prefix();
    work.sourceXmlKey = sourceXmlKey;
    work.status = PdfWorkStatus.PENDING;
    work.lastInputEventKey = inputEventKey;
    work.nextAttemptAt = now;
    work.createdAt = now;
    work.updatedAt = now;
    return work;
  }

  /**
   * Target key of the PDF, derived from the source key.
   *
   * @return the PDF object key
   */
  public String pdfKey() {
    return sourceXmlKey.substring(0, sourceXmlKey.length() - ".xml".length()) + ".pdf";
  }

  /**
   * Starts an attempt: the job is leased to a worker and the attempt is counted.
   *
   * @param now start time
   * @param leaseUntil time after which the job counts as orphaned
   */
  public void startAttempt(Instant now, Instant leaseUntil) {
    this.status = PdfWorkStatus.PROCESSING;
    this.attemptCount++;
    this.leaseUntil = leaseUntil;
    this.updatedAt = now;
  }

  /**
   * Records that the PDF was uploaded and now waits for its changelog.
   *
   * @param now upload time
   * @param htmlFingerprint fingerprint of the rendered HTML
   */
  public void markUploaded(Instant now, String htmlFingerprint) {
    this.status = PdfWorkStatus.PDF_UPLOADED;
    this.htmlFingerprint = htmlFingerprint;
    this.leaseUntil = null;
    this.pdfUploadedAt = now;
    this.updatedAt = now;
  }

  /**
   * Completes the job because the existing PDF already represents the same rendered content.
   *
   * @param htmlFingerprint fingerprint of the rendered HTML
   * @param now completion time
   */
  public void markSkippedUnchanged(String htmlFingerprint, Instant now) {
    this.status = PdfWorkStatus.SKIPPED_UNCHANGED;
    this.htmlFingerprint = htmlFingerprint;
    this.leaseUntil = null;
    this.completedAt = now;
    this.updatedAt = now;
  }

  /**
   * Finishes the job because the source file no longer exists; no retry follows.
   *
   * @param now completion time
   */
  public void markSourceMissing(Instant now) {
    this.status = PdfWorkStatus.SOURCE_MISSING;
    this.leaseUntil = null;
    this.completedAt = now;
    this.updatedAt = now;
  }

  /**
   * Schedules another attempt after a failure.
   *
   * @param error error description
   * @param nextAttemptAt earliest time of the next attempt
   * @param now time of the failure
   */
  public void scheduleRetry(String error, Instant nextAttemptAt, Instant now) {
    this.status = PdfWorkStatus.PENDING;
    this.leaseUntil = null;
    this.lastError = error;
    this.nextAttemptAt = nextAttemptAt;
    this.updatedAt = now;
  }

  /**
   * Finally fails the job; the record stays as history.
   *
   * @param error error description
   * @param now time of the failure
   */
  public void markFailed(String error, Instant now) {
    this.status = PdfWorkStatus.FAILED;
    this.leaseUntil = null;
    this.lastError = error;
    this.completedAt = now;
    this.updatedAt = now;
  }

  /**
   * Completes the job after its PDF changelog was written.
   *
   * @param now completion time
   */
  public void markDone(Instant now) {
    this.status = PdfWorkStatus.DONE;
    this.completedAt = now;
    this.updatedAt = now;
  }
}
