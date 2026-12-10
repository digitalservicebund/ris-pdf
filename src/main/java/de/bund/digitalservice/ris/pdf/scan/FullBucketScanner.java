package de.bund.digitalservice.ris.pdf.scan;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.document.CanonicalDocumentResolver;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Lists a whole bucket and queues every canonical document XML, used for {@code change_all}. A
 * failed scan is simply repeated from the start; queuing is idempotent.
 */
@Component
@CustomLog
@RequiredArgsConstructor
public class FullBucketScanner {

  private final PublicationStorageFactory storageFactory;
  private final CanonicalDocumentResolver resolver;
  private final PdfWorkQueue queue;

  /**
   * Queues all canonical documents of the bucket, regardless of existing PDFs.
   *
   * @param bucket bucket to scan
   * @param triggeringChangelogKey changelog with {@code change_all}, used as trigger of the jobs
   */
  public void scanAll(Bucket bucket, String triggeringChangelogKey) {
    var found = new AtomicLong();
    try (Stream<String> keys = storageFactory.forBucket(bucket).listKeys(bucket.prefix())) {
      keys.map(key -> resolver.resolve(bucket, key))
          .flatMap(Optional::stream)
          .forEach(candidate -> {
            queue.enqueue(candidate, triggeringChangelogKey);
            found.incrementAndGet();
          });
    }
    log.atInfo("scan.full-bucket-scanner.completed")
        .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
        .addMdcArgument(LoggingKeys.CHANGELOG_KEY, triggeringChangelogKey)
        .addMdcArgument(LoggingKeys.NUMBER_OF_CANONICAL_DOCUMENTS, found.get())
        .log("Full scan triggered by {} found {} canonical documents.");
  }
}
