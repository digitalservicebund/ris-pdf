package de.bund.digitalservice.ris.pdf.config;

/**
 * A publication bucket with the prefix under which documents and changelogs live.
 *
 * @param documentType document type stored in the bucket
 * @param name S3 bucket name
 * @param prefix key prefix, always ending with {@code /} (for example {@code V1/})
 */
public record Bucket(DocumentType documentType, String name, String prefix) {

  /**
   * Prefix under which input and PDF changelogs are stored.
   *
   * @return the changelog prefix, for example {@code V1/changelogs/}
   */
  public String changelogPrefix() {
    return prefix + "changelogs/";
  }
}
