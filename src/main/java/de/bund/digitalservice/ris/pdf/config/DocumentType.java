package de.bund.digitalservice.ris.pdf.config;

/** Document types for which PDFs are generated; each type has its own publication bucket. */
public enum DocumentType {
  CASELAW,
  NORMS,
  LITERATURE,
  ADM_BSG_BAG,
  ADM_VVBUND,
  ADM_BZST;

  private static final String NORMS_DOCUMENTATION_UNIT_FILE = "regelungstext-1.xml";
  private static final String XML_EXTENSION = ".xml";

  /**
   * Checks whether a key is the XML file that represents a documentation unit and triggers PDF
   * creation: {@code <folder>/<folder>.xml}, for norms {@code <folder>/regelungstext-1.xml}.
   *
   * @param key full object key
   * @return true if the key is the documentation unit XML
   */
  public boolean isMainXml(String key) {
    int fileStart = key.lastIndexOf('/') + 1;
    if (fileStart == 0 || !key.endsWith(XML_EXTENSION)) {
      return false;
    }
    String fileName = key.substring(fileStart);
    if (this == NORMS) {
      return fileName.equals(NORMS_DOCUMENTATION_UNIT_FILE);
    }
    int folderStart = key.lastIndexOf('/', fileStart - 2) + 1;
    String folder = key.substring(folderStart, fileStart - 1);
    return !folder.isEmpty() && fileName.equals(folder + XML_EXTENSION);
  }
}
