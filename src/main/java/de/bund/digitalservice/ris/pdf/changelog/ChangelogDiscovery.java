package de.bund.digitalservice.ris.pdf.changelog;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Finds the changelogs of a bucket that still have to be processed. */
@Component
public class ChangelogDiscovery {

  private final PublicationStorageFactory storageFactory;

  /**
   * Creates the discovery.
   *
   * @param storageFactory access to the bucket storage
   */
  public ChangelogDiscovery(PublicationStorageFactory storageFactory) {
    this.storageFactory = storageFactory;
  }

  /**
   * Lists JSON files under the changelog prefix in S3 key order as a fixed snapshot. Changelogs
   * arriving after the call are not part of the snapshot.
   *
   * @param bucket bucket to scan
   * @param lastProcessedKey exclusive S3 listing start key, or empty to list from the beginning
   * @return discovered JSON changelogs in S3 key order
   */
  public List<String> snapshot(Bucket bucket, Optional<String> lastProcessedKey) {
    try (Stream<String> keys =
        storageFactory.forBucket(bucket).listKeys(bucket.changelogPrefix(), lastProcessedKey)) {
      return keys.filter(key -> key.endsWith(".json")).toList();
    }
  }
}
