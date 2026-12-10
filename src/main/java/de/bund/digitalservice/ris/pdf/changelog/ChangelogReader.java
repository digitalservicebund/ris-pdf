package de.bund.digitalservice.ris.pdf.changelog;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.stereotype.Component;

/** Reads an input changelog completely from the start; no cursor is kept. */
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
   * Loads a changelog from the bucket.
   *
   * @param bucket bucket containing the changelog
   * @param changelog changelog to read
   * @return the parsed content
   * @throws RisException if the changelog cannot be read or parsed; it must then be read again from
   *     the start
   */
  public Changelog read(Bucket bucket, ChangelogKey changelog) {
    try (InputStream in = storageFactory.forBucket(bucket).open(changelog.s3Key())) {
      return Changelog.parse(in);
    } catch (IOException e) {
      throw new RisException("Cannot read changelog " + changelog.s3Key(), e);
    }
  }
}
