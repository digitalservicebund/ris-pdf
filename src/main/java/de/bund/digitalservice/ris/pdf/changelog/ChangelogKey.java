package de.bund.digitalservice.ris.pdf.changelog;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Key of an input or PDF changelog.
 *
 * @param s3Key full object key
 * @param suffix optional suffix after the timestamp (for example {@code norms}), may be null
 */
public record ChangelogKey(String s3Key, String suffix) {

  private static final Pattern FILE_NAME =
      Pattern.compile(
          "^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?Z)(?:-(.+))?\\.json$");
  private static final String PDF_SUFFIX = "pdf";

  /**
   * Parses a changelog object key with a plain timestamp name or a name with suffix.
   *
   * @param s3Key full object key
   * @return the parsed key, or empty if the file name is not a changelog name
   */
  public static Optional<ChangelogKey> parse(String s3Key) {
    String fileName = s3Key.substring(s3Key.lastIndexOf('/') + 1);
    Matcher matcher = FILE_NAME.matcher(fileName);
    if (!matcher.matches()) {
      return Optional.empty();
    }
    try {
      Instant.parse(matcher.group(1));
      return Optional.of(new ChangelogKey(s3Key, matcher.group(2)));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  /**
   * Whether this changelog was written by this service and must not be used as input.
   *
   * @return true for changelogs with the {@code -pdf} suffix
   */
  public boolean isPdfChangelog() {
    return suffix != null && (suffix.equals(PDF_SUFFIX) || suffix.endsWith("-" + PDF_SUFFIX));
  }
}
