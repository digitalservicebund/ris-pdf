package de.bund.digitalservice.ris.pdf.render;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import java.io.InputStream;

/** Converts the documentation unit XML of one document type into print-ready HTML. */
public interface HtmlRenderer {

  /**
   * Whether this renderer handles the document type.
   *
   * @param type document type
   * @return true if documents of this type can be rendered
   */
  boolean supports(DocumentType type);

  /**
   * Renders the document. Referenced resources such as images are loaded from the same bucket.
   *
   * @param bucket bucket containing the document
   * @param sourceXmlKey full key of the documentation unit XML
   * @param xml content of the documentation unit XML; closed by the caller
   * @return the HTML document
   */
  String toHtml(Bucket bucket, String sourceXmlKey, InputStream xml);
}
