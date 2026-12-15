package de.bund.digitalservice.ris.pdf.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration of one publication bucket. Credentials come from mounted secrets and must never be
 * logged.
 *
 * @param documentType document type stored in this bucket
 * @param name S3 bucket name
 * @param prefix key prefix as configured; may be empty and is not normalized
 * @param endpoint required S3 endpoint
 * @param accessKeyId dedicated access key of this bucket
 * @param secretAccessKey dedicated secret key of this bucket
 * @param region required S3 region
 * @param htmlFingerprintIgnoreXpaths XPath expressions identifying volatile HTML to omit from
 *     fingerprint calculation
 */
public record BucketConfig(
    @NotNull DocumentType documentType,
    @NotBlank String name,
    @NotNull String prefix,
    @NotBlank String endpoint,
    @NotBlank String accessKeyId,
    @NotBlank String secretAccessKey,
    @NotBlank String region,
    @DefaultValue @NotNull List<String> htmlFingerprintIgnoreXpaths) {

  @Override
  public String toString() {
    return "BucketConfig[documentType="
        + documentType
        + ", name="
        + name
        + ", prefix="
        + prefix
        + ", endpoint="
        + endpoint
        + ", accessKeyIdConfigured="
        + (accessKeyId != null && !accessKeyId.isBlank())
        + ", secretAccessKeyConfigured="
        + (secretAccessKey != null && !secretAccessKey.isBlank())
        + ", region="
        + region
        + ", htmlFingerprintIgnoreXpaths="
        + htmlFingerprintIgnoreXpaths
        + "]";
  }
}
