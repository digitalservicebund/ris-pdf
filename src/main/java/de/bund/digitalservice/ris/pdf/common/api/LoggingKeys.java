package de.bund.digitalservice.ris.pdf.common.api;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Registry for global, technical logging keys used across the application. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LoggingKeys {
  public static final String RUN_ID = "run-id";
  public static final String LOG_IDENTIFIER = "log-identifier";
}
