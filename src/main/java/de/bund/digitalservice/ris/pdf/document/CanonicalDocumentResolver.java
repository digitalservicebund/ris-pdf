package de.bund.digitalservice.ris.pdf.document;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Decides which changed keys are canonical document XMLs; everything else is ignored. */
@Component
public class CanonicalDocumentResolver {

  /**
   * Maps a key to a PDF candidate if it is the canonical XML of a document in this bucket.
   * Attachments, images, other XML files and keys outside the bucket prefix yield empty.
   *
   * @param bucket bucket the key belongs to
   * @param key full object key
   * @return the candidate, or empty if the key does not trigger PDF creation
   */
  public Optional<DocumentCandidate> resolve(Bucket bucket, String key) {
    if (!key.startsWith(bucket.prefix()) || !bucket.documentType().isCanonicalXml(key)) {
      return Optional.empty();
    }
    return Optional.of(new DocumentCandidate(bucket, key));
  }
}
