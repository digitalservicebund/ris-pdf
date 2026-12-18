package de.bund.digitalservice.ris.pdf.work;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence of {@link PdfWork}. */
public interface PdfWorkRepository extends JpaRepository<PdfWork, UUID> {

  /** Disables materialization in the current transaction. */
  @Modifying
  @Query(value = "SET LOCAL enable_material = off", nativeQuery = true)
  void disableMaterializationForCurrentTransaction();

  /**
   * Counts work items in a status.
   *
   * @param status status to count
   * @return number of work items
   */
  long countByStatus(PdfWorkStatus status);

  /**
   * Merges a new trigger into the pending jobs of several source files in a single atomic
   * statement, so that a worker claiming a job concurrently is never merged into.
   *
   * @param bucketName bucket name
   * @param prefix key prefix
   * @param sourceXmlKeys documentation unit XML keys
   * @param inputEventKey changelog that requested the PDFs
   * @param now time of the update
   * @return the source keys that had a pending job and were merged
   */
  @Query(
      nativeQuery = true,
      value =
          """
          UPDATE pdf_document_work
          SET last_input_event_key = :inputEventKey, attempt_count = 0, next_attempt_at = :now,
              last_error = NULL, updated_at = :now
          WHERE bucket_name = :bucketName AND prefix = :prefix
            AND source_xml_key IN (:sourceXmlKeys) AND status = 'PENDING'
          RETURNING source_xml_key
          """)
  Set<String> coalescePendingAll(
      @Param("bucketName") String bucketName,
      @Param("prefix") String prefix,
      @Param("sourceXmlKeys") Collection<String> sourceXmlKeys,
      @Param("inputEventKey") String inputEventKey,
      @Param("now") Instant now);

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
