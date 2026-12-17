package de.bund.digitalservice.ris.pdf.scan;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnitResolver;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Lists a whole bucket and queues every documentation unit XML, used for {@code change_all}. A
 * failed scan is simply repeated from the start; queuing is idempotent.
 */
@Component
@CustomLog
@RequiredArgsConstructor
public class FullBucketScanner {

  private final PublicationStorageFactory storageFactory;
  private final DocumentationUnitResolver resolver;
  private final PdfWorkQueue queue;

  /**
   * Queues all documentation units of the bucket, regardless of existing PDFs.
   *
   * @param bucket bucket to scan
   * @param triggeringChangelogKey changelog with {@code change_all}, used as trigger of the jobs
   */
  public void scanAll(Bucket bucket, String triggeringChangelogKey) {
    var found = new AtomicLong();
    var batch = new ArrayList<String>(PdfWorkQueue.ENQUEUE_BATCH_SIZE);
    try (Stream<String> keys = storageFactory.forBucket(bucket).listKeys(bucket.prefix())) {
      keys.map(bucket::relativePath)
          .map(path -> resolver.resolve(bucket, path))
          .flatMap(Optional::stream)
          .forEach(documentationUnit -> {
            batch.add(documentationUnit.sourceXmlKey());
            found.incrementAndGet();
            if (batch.size() >= PdfWorkQueue.ENQUEUE_BATCH_SIZE) {
              queue.enqueueAll(bucket, List.copyOf(batch), triggeringChangelogKey);
              batch.clear();
            }
          });
    }
    if (!batch.isEmpty()) {
      queue.enqueueAll(bucket, batch, triggeringChangelogKey);
    }
    log.atInfo("scan.full-bucket-scanner.completed")
        .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
        .addMdcArgument(LoggingKeys.CHANGELOG_KEY, triggeringChangelogKey)
        .addMdcArgument(LoggingKeys.NUMBER_OF_DOCUMENTATION_UNITS, found.get())
        .log("Full scan triggered by {} found {} documentation units.");
  }
}
