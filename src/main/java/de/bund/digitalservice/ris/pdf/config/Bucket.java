package de.bund.digitalservice.ris.pdf.config;

import de.bund.digitalservice.ris.pdf.common.api.RisException;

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

  /**
   * Builds a full S3 key from a path relative to this bucket's configured prefix.
   *
   * @param relativePath path recorded in a changelog
   * @return full S3 key
   */
  public String fullKey(String relativePath) {
    return prefix + relativePath;
  }

  /**
   * Removes this bucket's configured prefix from a full S3 key.
   *
   * @param fullKey full S3 object key
   * @return path relative to this bucket's configured prefix
   */
  public String relativePath(String fullKey) {
    if (!fullKey.startsWith(prefix)) {
      throw new RisException(
          "Object key %s is outside bucket prefix %s".formatted(fullKey, prefix));
    }
    return fullKey.substring(prefix.length());
  }
}
