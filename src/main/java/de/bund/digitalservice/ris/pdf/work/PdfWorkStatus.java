package de.bund.digitalservice.ris.pdf.work;

/** Lifecycle of a PDF creation job. */
public enum PdfWorkStatus {
  PENDING,
  PROCESSING,
  PDF_UPLOADED,
  DONE,
  SKIPPED_UNCHANGED,
  FAILED,
  SOURCE_MISSING
}
