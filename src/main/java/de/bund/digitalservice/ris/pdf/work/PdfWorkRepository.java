package de.bund.digitalservice.ris.pdf.work;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence of {@link PdfWork}. */
public interface PdfWorkRepository extends JpaRepository<PdfWork, UUID> {

  /**
   * Counts work items in a status.
   *
   * @param status status to count
   * @return number of work items
   */
  long countByStatus(PdfWorkStatus status);

  /**
   * Whether a job of the source file was already triggered or merged by this changelog.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param sourceXmlKey documentation unit XML key
   * @param lastInputEventKey changelog key
   * @return true if such a job exists
   */
  boolean existsByBucketNameAndPrefixAndSourceXmlKeyAndLastInputEventKey(
      String bucketName, String prefix, String sourceXmlKey, String lastInputEventKey);

  /**
   * Whether the source file has a pending job.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param sourceXmlKey documentation unit XML key
   * @param status status to look for
   * @return true if such a job exists
   */
  boolean existsByBucketNameAndPrefixAndSourceXmlKeyAndStatus(
      String bucketName, String prefix, String sourceXmlKey, PdfWorkStatus status);

  /**
   * Merges a new trigger into the pending job of the source file in a single atomic statement, so
   * that a worker claiming the job concurrently is never merged into.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param sourceXmlKey documentation unit XML key
   * @param inputEventKey changelog that requested the PDF
   * @param now time of the update
   * @param pending the {@code PENDING} status
   * @return number of merged jobs, 0 if no pending job exists
   */
  @Modifying
  @Query(
      """
      update PdfWork w
      set w.lastInputEventKey = :inputEventKey, w.attemptCount = 0, w.nextAttemptAt = :now,
          w.lastError = null, w.updatedAt = :now
      where w.bucketName = :bucketName and w.prefix = :prefix
        and w.sourceXmlKey = :sourceXmlKey and w.status = :pending
      """)
  int coalescePending(
      @Param("bucketName") String bucketName,
      @Param("prefix") String prefix,
      @Param("sourceXmlKey") String sourceXmlKey,
      @Param("inputEventKey") String inputEventKey,
      @Param("now") Instant now,
      @Param("pending") PdfWorkStatus pending);

  /**
   * Locks an expired processing job that has exhausted its attempts.
   *
   * @param now reference time
   * @param maxAttempts maximum number of attempts
   * @return the locked job, if an exhausted lease exists
   */
  @Query(
      nativeQuery = true,
      value =
          """
          SELECT w.* FROM pdf_document_work w
          WHERE w.status = 'PROCESSING' AND w.lease_until < :now AND w.attempt_count >= :maxAttempts
          ORDER BY w.lease_until
          LIMIT 1
          FOR UPDATE SKIP LOCKED
          """)
  Optional<PdfWork> lockNextExhaustedProcessing(
      @Param("now") Instant now, @Param("maxAttempts") int maxAttempts);

  /**
   * Locks the earliest due pending job that has no other processing job for its source. Rows locked
   * by another transaction are skipped.
   *
   * @param now reference time
   * @return the locked job, if one is due
   */
  @Query(
      nativeQuery = true,
      value =
          """
          SELECT w.* FROM pdf_document_work w
          WHERE w.status = 'PENDING' AND w.next_attempt_at <= :now
            AND NOT EXISTS (SELECT 1 FROM pdf_document_work o
                            WHERE o.bucket_name = w.bucket_name AND o.prefix = w.prefix
                              AND o.source_xml_key = w.source_xml_key
                              AND o.status = 'PROCESSING')
          ORDER BY w.next_attempt_at
          LIMIT 1
          FOR UPDATE SKIP LOCKED
          """)
  Optional<PdfWork> lockNextDuePending(@Param("now") Instant now);

  /**
   * Locks the earliest expired processing job for lease recovery. Rows locked by another
   * transaction are skipped.
   *
   * @param now reference time
   * @return the locked job, if a lease expired
   */
  @Query(
      nativeQuery = true,
      value =
          """
          SELECT w.* FROM pdf_document_work w
          WHERE w.status = 'PROCESSING' AND w.lease_until < :now
          ORDER BY w.lease_until
          LIMIT 1
          FOR UPDATE SKIP LOCKED
          """)
  Optional<PdfWork> lockNextExpiredProcessing(@Param("now") Instant now);

  /**
   * Finds uploaded PDFs that wait for a PDF changelog.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param status the {@code PDF_UPLOADED} status
   * @return matching jobs
   */
  List<PdfWork> findByBucketNameAndPrefixAndStatus(
      String bucketName, String prefix, PdfWorkStatus status);

  /**
   * Finds the most recently recorded rendered HTML fingerprint for a document.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param sourceXmlKey documentation unit XML key
   * @return latest fingerprint, if one has been recorded
   */
  @Query(
      value =
          """
          SELECT html_fingerprint FROM pdf_document_work
          WHERE bucket_name = :bucketName AND prefix = :prefix AND source_xml_key = :sourceXmlKey
            AND html_fingerprint IS NOT NULL
          ORDER BY updated_at DESC
          LIMIT 1
          """,
      nativeQuery = true)
  Optional<String> findLatestHtmlFingerprint(
      @Param("bucketName") String bucketName,
      @Param("prefix") String prefix,
      @Param("sourceXmlKey") String sourceXmlKey);

  /**
   * Whether jobs are due or running; pending retries in the future do not count.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param now reference time
   * @param pending the {@code PENDING} status
   * @param processing the {@code PROCESSING} status
   * @return true if a due pending or any processing job exists
   */
  @Query(
      """
      select count(w) > 0 from PdfWork w
      where w.bucketName = :bucketName and w.prefix = :prefix
        and (w.status = :processing or (w.status = :pending and w.nextAttemptAt <= :now))
      """)
  boolean hasOpenWork(
      @Param("bucketName") String bucketName,
      @Param("prefix") String prefix,
      @Param("now") Instant now,
      @Param("pending") PdfWorkStatus pending,
      @Param("processing") PdfWorkStatus processing);
}
