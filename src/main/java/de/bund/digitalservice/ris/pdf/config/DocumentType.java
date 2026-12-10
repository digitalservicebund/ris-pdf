package de.bund.digitalservice.ris.pdf.config;

/** Document types for which PDFs are generated; each type has its own publication bucket. */
public enum DocumentType {
  CASELAW,
  NORMS,
  LITERATURE,
  ADM_BSG_BAG,
  ADM_VVBUND,
  ADM_BZST;

  private static final String NORMS_CANONICAL_FILE = "regelungstext-1.xml";
  private static final String XML_EXTENSION = ".xml";

  /**
   * Checks whether a key points to the canonical XML of a document, the only file that triggers PDF
   * creation: {@code <folder>/<folder>.xml}, for norms {@code <folder>/regelungstext-1.xml}.
   *
   * @param key full object key
   * @return true if the key is the canonical document XML
   */
  public boolean isCanonicalXml(String key) {
    int fileStart = key.lastIndexOf('/') + 1;
    if (fileStart == 0 || !key.endsWith(XML_EXTENSION)) {
      return false;
    }
    String fileName = key.substring(fileStart);
    if (this == NORMS) {
      return fileName.equals(NORMS_CANONICAL_FILE);
    }
    int folderStart = key.lastIndexOf('/', fileStart - 2) + 1;
    String folder = key.substring(folderStart, fileStart - 1);
    return !folder.isEmpty() && fileName.equals(folder + XML_EXTENSION);
  }
}
