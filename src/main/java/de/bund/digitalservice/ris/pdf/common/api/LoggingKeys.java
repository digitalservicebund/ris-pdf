package de.bund.digitalservice.ris.pdf.common.api;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Registry for global, technical logging keys used across the application. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LoggingKeys {
  public static final String RUN_ID = "run-id";
  public static final String LOG_IDENTIFIER = "log-identifier";
  public static final String BUCKET_NAME = "bucket-name";
  public static final String SOURCE_KEY = "source-key";
  public static final String CHANGELOG_KEY = "changelog-key";
  public static final String ATTEMPT_COUNT = "attempt-count";
  public static final String WAIT_TIME_SECONDS = "wait-time-seconds";
}
