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
  public static final String WORK_ID = "work-id";
  public static final String PDF_KEY = "pdf-key";
  public static final String NUMBER_OF_CHANGED_ENTRIES = "number-of-changed-entries";
  public static final String NUMBER_OF_RESOLVED_DOCUMENTATION_UNITS =
      "number-of-resolved-documentation-units";
  public static final String NUMBER_OF_DOCUMENTATION_UNITS = "number-of-documentation-units";
  public static final String NUMBER_OF_CREATED_WORK_ITEMS = "number-of-created-work-items";
  public static final String NUMBER_OF_MERGED_WORK_ITEMS = "number-of-merged-work-items";
  public static final String NUMBER_OF_PDFS = "number-of-pdfs";
  public static final String NUMBER_OF_WORKERS = "number-of-workers";
}
