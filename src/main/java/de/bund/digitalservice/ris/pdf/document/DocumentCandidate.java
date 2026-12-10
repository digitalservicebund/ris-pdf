package de.bund.digitalservice.ris.pdf.document;

import de.bund.digitalservice.ris.pdf.config.Bucket;

/**
 * A canonical document XML that needs a PDF.
 *
 * @param bucket bucket containing the document
 * @param sourceXmlKey full key of the canonical XML
 */
public record DocumentCandidate(Bucket bucket, String sourceXmlKey) {

  /**
   * Target key of the PDF: same folder and name as the XML, with a {@code .pdf} extension.
   *
   * @return the PDF object key
   */
  public String pdfKey() {
    return sourceXmlKey.substring(0, sourceXmlKey.length() - ".xml".length()) + ".pdf";
  }
}
