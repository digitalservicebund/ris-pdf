package de.bund.digitalservice.ris.pdf.config;

import jakarta.validation.constraints.NotBlank;

/**
 * Configuration of one publication bucket. Credentials come from mounted secrets and must never be
 * logged.
 *
 * @param name S3 bucket name
 * @param prefix key prefix, defaults to {@code V1/}
 * @param endpoint optional S3 endpoint override
 * @param accessKeyId dedicated access key of this bucket
 * @param secretAccessKey dedicated secret key of this bucket
 * @param region S3 region, defaults to {@code eu-de}
 */
public record BucketConfig(
    @NotBlank String name,
    String prefix,
    String endpoint,
    @NotBlank String accessKeyId,
    @NotBlank String secretAccessKey,
    String region) {

  private static final String DEFAULT_PREFIX = "V1/";
  private static final String DEFAULT_REGION = "eu-de";

  public BucketConfig {
    if (region == null || region.isBlank()) {
      region = DEFAULT_REGION;
    }
    if (prefix == null || prefix.isBlank()) {
      prefix = DEFAULT_PREFIX;
    } else if (!prefix.endsWith("/")) {
      prefix = prefix + "/";
    }
  }

  @Override
  public String toString() {
    return "BucketConfig[name="
        + name
        + ", prefix="
        + prefix
        + ", endpoint="
        + endpoint
        + ", region="
        + region
        + "]";
  }
}
