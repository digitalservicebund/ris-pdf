package de.bund.digitalservice.ris.pdf.document;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Decides which changed keys are documentation-unit XMLs; everything else is ignored. */
@Component
public class DocumentationUnitResolver {

  /**
   * Maps a key to a documentation unit if it is the unit's XML file in this bucket. Attachments,
   * images, other XML files and keys outside the bucket prefix yield empty.
   *
   * @param bucket bucket the key belongs to
   * @param key full object key
   * @return the documentation unit, or empty if the key does not trigger PDF creation
   */
  public Optional<DocumentationUnit> resolve(Bucket bucket, String key) {
    if (!key.startsWith(bucket.prefix()) || !bucket.documentType().isMainXml(key)) {
      return Optional.empty();
    }
    return Optional.of(new DocumentationUnit(bucket, key));
  }
}
