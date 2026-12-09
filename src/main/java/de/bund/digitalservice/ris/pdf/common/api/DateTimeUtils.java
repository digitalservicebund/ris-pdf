package de.bund.digitalservice.ris.pdf.common.api;

import java.time.format.DateTimeFormatter;

/**
 * Provides centralized date and time formatting utilities to ensure consistent timestamp
 * representations across the application.
 */
public class DateTimeUtils {
  private DateTimeUtils() {
    /* This utility class should not be instantiated */
  }

  private static final String RUN_ID_DATE_TIME_PATTERN = "yyyy-MM-dd_HH:mm:ss";
  public static final DateTimeFormatter RUN_ID_DATE_TIME_FORMATTER =
      DateTimeFormatter.ofPattern(RUN_ID_DATE_TIME_PATTERN);

  public static final DateTimeFormatter FALLBACK_FILENAME_DATE_TIME_FORMATTER =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
}
