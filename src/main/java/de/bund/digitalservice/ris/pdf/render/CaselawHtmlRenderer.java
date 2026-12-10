package de.bund.digitalservice.ris.pdf.render;

import de.bund.digitalservice.ris.html.service.xslt.CaselawPdfXsltTransformer;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Renders case law documents with {@code ris-html-transformation}. */
@Component
public class CaselawHtmlRenderer implements HtmlRenderer {

  private final PublicationStorageFactory storageFactory;
  private final CaselawPdfXsltTransformer transformer = new CaselawPdfXsltTransformer();

  /**
   * Creates the renderer.
   *
   * @param storageFactory access to the bucket that contains the referenced images
   */
  public CaselawHtmlRenderer(PublicationStorageFactory storageFactory) {
    this.storageFactory = storageFactory;
  }

  @Override
  public boolean supports(DocumentType type) {
    return type == DocumentType.CASELAW;
  }

  @Override
  public String toHtml(Bucket bucket, String sourceXmlKey, InputStream xml) {
    PublicationStorage storage = storageFactory.forBucket(bucket);
    String folder = sourceXmlKey.substring(0, sourceXmlKey.lastIndexOf('/') + 1);
    try {
      return transformer.transform(
          xml.readAllBytes(), reference -> loadImage(storage, folder, reference));
    } catch (IOException | RuntimeException e) {
      throw new RisException("Cannot render " + sourceXmlKey, e);
    }
  }

  private CaselawPdfXsltTransformer.ResolvedImage loadImage(
      PublicationStorage storage, String folder, String reference)
      throws CaselawPdfXsltTransformer.ImageResolver.ImageNotFoundException {
    try (InputStream image = storage.open(folder + reference)) {
      return new CaselawPdfXsltTransformer.ResolvedImage(
          image.readAllBytes(), mediaType(reference));
    } catch (IOException | RisException e) {
      throw new CaselawPdfXsltTransformer.ImageResolver.ImageNotFoundException(
          "Cannot load image " + reference, e);
    }
  }

  private static String mediaType(String fileName) {
    String lower = fileName.toLowerCase(Locale.ROOT);
    if (lower.endsWith(".png")) {
      return "image/png";
    } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
      return "image/jpeg";
    } else if (lower.endsWith(".gif")) {
      return "image/gif";
    } else if (lower.endsWith(".svg")) {
      return "image/svg+xml";
    }
    return "application/octet-stream";
  }
}
