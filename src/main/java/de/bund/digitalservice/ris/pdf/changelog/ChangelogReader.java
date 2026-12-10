package de.bund.digitalservice.ris.pdf.changelog;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Discovers changelogs in a bucket and reads them completely; no cursor is kept. */
@Component
public class ChangelogReader {

  private final PublicationStorageFactory storageFactory;

  /**
   * Creates the reader.
   *
   * @param storageFactory access to the bucket storage
   */
  public ChangelogReader(PublicationStorageFactory storageFactory) {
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

  /**
   * Loads a changelog from the bucket.
   *
   * @param bucket bucket containing the changelog
   * @param changelogKey key of the changelog to read
   * @return the parsed content
   * @throws RisException if the changelog cannot be read or parsed; it must then be read again from
   *     the start
   */
  public Changelog read(Bucket bucket, String changelogKey) {
    try (InputStream in = storageFactory.forBucket(bucket).open(changelogKey)) {
      return Changelog.parse(in);
    } catch (IOException e) {
      throw new RisException("Cannot read changelog " + changelogKey, e);
    }
  }
}
