package de.bund.digitalservice.ris.pdf.changelog;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Finds the input changelogs of a bucket that still have to be processed. */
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
   * Lists the input changelogs in chronological order as a fixed snapshot. Changelogs written by
   * this service ({@code -pdf}) are skipped. Changelogs arriving after the call are not part of the
   * snapshot.
   *
   * @param bucket bucket to scan
   * @param lastProcessedKey checkpoint, or empty if no changelog has been processed yet (all
   *     changelogs are returned)
   * @return changelogs strictly after the checkpoint, oldest first
   * @throws RisException if the checkpoint is not a valid changelog key
   */
  public List<ChangelogKey> snapshot(Bucket bucket, Optional<String> lastProcessedKey) {
    Optional<ChangelogKey> checkpoint =
        lastProcessedKey.map(key ->
            ChangelogKey.parse(key)
                .orElseThrow(() -> new RisException("Invalid changelog checkpoint " + key)));
    try (Stream<String> keys =
        storageFactory.forBucket(bucket).listKeys(bucket.changelogPrefix(), lastProcessedKey)) {
      return keys.map(ChangelogKey::parse)
          .flatMap(Optional::stream)
          .filter(key -> !key.isPdfChangelog())
          .filter(key -> checkpoint.isEmpty() || key.compareTo(checkpoint.get()) > 0)
          .sorted()
          .toList();
    }
  }
}
