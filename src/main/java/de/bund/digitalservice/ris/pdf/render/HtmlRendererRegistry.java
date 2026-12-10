package de.bund.digitalservice.ris.pdf.render;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import java.util.List;
import org.springframework.stereotype.Component;

/** Finds the renderer of a document type; checks at startup that every configured type has one. */
@Component
public class HtmlRendererRegistry {

  private final List<HtmlRenderer> renderers;

  /**
   * Creates the registry.
   *
   * @param renderers all available renderers
   * @param bucketRegistry configured buckets
   * @throws RisException if a configured document type has no renderer
   */
  public HtmlRendererRegistry(List<HtmlRenderer> renderers, BucketRegistry bucketRegistry) {
    this.renderers = List.copyOf(renderers);
    for (Bucket bucket : bucketRegistry.activeBuckets()) {
      forType(bucket.documentType());
    }
  }

  /**
   * Looks up the renderer of a document type.
   *
   * @param type document type
   * @return the renderer
   * @throws RisException if no renderer supports the type
   */
  public HtmlRenderer forType(DocumentType type) {
    return renderers.stream()
        .filter(renderer -> renderer.supports(type))
        .findFirst()
        .orElseThrow(() -> new RisException("No HTML renderer for document type " + type));
  }
}
