package de.bund.digitalservice.ris.pdf.document;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Resolves prefix-relative changelog paths to documentation units; everything else is ignored. */
@Component
public class DocumentationUnitResolver {

  /**
   * Maps a prefix-relative path to a documentation unit if it is the unit's XML file in this
   * bucket. Attachments, images and other XML files yield empty.
   *
   * @param bucket bucket the path belongs to
   * @param relativePath path from the changelog's {@code changed} array
   * @return the documentation unit, or empty if the key does not trigger PDF creation
   */
  public Optional<DocumentationUnit> resolve(Bucket bucket, String relativePath) {
    String sourceXmlKey = bucket.fullKey(relativePath);
    if (!bucket.documentType().isMainXml(sourceXmlKey)) {
      return Optional.empty();
    }
    return Optional.of(new DocumentationUnit(bucket, sourceXmlKey));
  }
}
