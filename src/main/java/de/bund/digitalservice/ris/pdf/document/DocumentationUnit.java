package de.bund.digitalservice.ris.pdf.document;

import de.bund.digitalservice.ris.pdf.config.Bucket;

/**
 * A documentation unit represented by its XML in a bucket.
 *
 * @param bucket bucket containing the documentation unit
 * @param sourceXmlKey full key of the documentation unit XML
 */
public record DocumentationUnit(Bucket bucket, String sourceXmlKey) {

  /**
   * Target key of the PDF: same folder and name as the XML, with a {@code .pdf} extension.
   *
   * @return the PDF object key
   */
  public String pdfKey() {
    return sourceXmlKey.substring(0, sourceXmlKey.length() - ".xml".length()) + ".pdf";
  }
}
