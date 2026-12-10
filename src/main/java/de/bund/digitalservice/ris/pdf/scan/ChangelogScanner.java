package de.bund.digitalservice.ris.pdf.scan;

import de.bund.digitalservice.ris.pdf.changelog.BucketStateService;
import de.bund.digitalservice.ris.pdf.changelog.Changelog;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogDiscovery;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogKey;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogReader;
import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.document.CanonicalDocumentResolver;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reads new input changelogs chronologically and turns their changed documents into queued PDF
 * jobs. The checkpoint only moves forward after a changelog was taken over completely.
 */
@Component
@CustomLog
@RequiredArgsConstructor
public class ChangelogScanner {

  private final BucketRegistry registry;
  private final BucketStateService bucketState;
  private final ChangelogDiscovery discovery;
  private final ChangelogReader reader;
  private final CanonicalDocumentResolver resolver;
  private final FullBucketScanner fullBucketScanner;
  private final PdfWorkQueue queue;

  /**
   * Scans all configured buckets. A failure in one bucket is logged and does not stop the others;
   * the failed changelog is read again from the start in the next run.
   */
  @Scheduled(fixedDelayString = "${ris.pdf.changelog-poll-interval:30s}")
  public void scanAll() {
    for (Bucket bucket : registry.activeBuckets()) {
      try {
        scan(bucket);
      } catch (RisException e) {
        log.atError("scan.changelog-scanner.scan-failed")
            .addMdcArgument(LoggingKeys.BUCKET_NAME, bucket.name())
            .setCauseArgument(e)
            .log("Scanning bucket {} failed: {}");
      }
    }
  }

  /**
   * Processes the changelogs of one bucket that follow the checkpoint. There is no initial bucket
   * scan; only a changelog with {@code change_all} triggers a full scan, after which the checkpoint
   * jumps to the newest changelog of the snapshot taken at the start of this run.
   *
   * @param bucket bucket to scan
   * @throws RisException if a changelog cannot be read or taken over; the checkpoint stays at the
   *     last completely processed changelog
   */
  public void scan(Bucket bucket) {
    List<ChangelogKey> snapshot = discovery.snapshot(bucket, bucketState.checkpoint(bucket));
    for (ChangelogKey changelog : snapshot) {
      Changelog content = reader.read(bucket, changelog);
      if (content.changeAll()) {
        fullBucketScanner.scanAll(bucket, changelog.s3Key());
        bucketState.advanceCheckpoint(bucket, snapshot.getLast().s3Key());
        return;
      }
      AtomicLong resolved = new AtomicLong();
      content
          .changed()
          .forEach(path ->
              resolver
                  .resolve(bucket, path)
                  .ifPresent(candidate -> {
                    queue.enqueue(candidate, changelog.s3Key());
                    resolved.incrementAndGet();
                  }));
      bucketState.advanceCheckpoint(bucket, changelog.s3Key());
      log.atInfo("scan.changelog-scanner.changelog-processed")
          .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
          .addMdcArgument(LoggingKeys.CHANGELOG_KEY, changelog.s3Key())
          .addMdcArgument(LoggingKeys.NUMBER_OF_CHANGED_ENTRIES, content.changed().size())
          .addMdcArgument(LoggingKeys.NUMBER_OF_RESOLVED_DOCUMENTS, resolved.get())
          .log("Processed changelog {} with {} changed entries; resolved {} documents.");
    }
  }
}
