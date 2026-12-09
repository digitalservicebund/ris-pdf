package de.bund.digitalservice.ris.pdf.common.api;

/** Used for flagging domain-specific issues during the application run. */
public class RisException extends RuntimeException {
  public RisException(String message, Exception ex) {
    super(message, ex);
  }

  public RisException(String message) {
    super(message);
  }
}
