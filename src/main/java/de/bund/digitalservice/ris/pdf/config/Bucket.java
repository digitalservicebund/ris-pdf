package de.bund.digitalservice.ris.pdf.config;

/**
 * A publication bucket with the prefix under which documents and changelogs live.
 *
 * @param documentType document type stored in the bucket
 * @param name S3 bucket name
 * @param prefix configured key prefix as provided; may be empty
 */
public record Bucket(DocumentType documentType, String name, String prefix) {

  /**
   * Prefix under which changelogs are stored.
   *
   * @return the changelog prefix, for example {@code V1/changelogs/}
   */
  public String changelogPrefix() {
    return prefix + "changelogs/";
  }
}
