package de.bund.digitalservice.ris.pdf.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration of the PDF service.
 *
 * @param buckets configured buckets; only configured document types are processed
 * @param workerCount number of parallel PDF workers
 * @param weasyPrint WeasyPrint client settings
 * @param maxRetries retries after the first attempt
 * @param retryBackoff minimum delay between attempts of the same document
 * @param leaseDuration time after which a claimed job counts as orphaned
 */
@Validated
@ConfigurationProperties("ris.pdf")
public record PdfProperties(
    @NotNull List<@Valid BucketConfig> buckets,
    @DefaultValue("20") @Positive int workerCount,
    @DefaultValue @Valid WeasyPrint weasyPrint,
    @DefaultValue("3") int maxRetries,
    @DefaultValue("15m") Duration retryBackoff,
    @DefaultValue("30m") Duration leaseDuration) {

  @Override
  public String toString() {
    return "PdfProperties[buckets="
        + buckets
        + ", workerCount="
        + workerCount
        + ", weasyPrint="
        + weasyPrint
        + ", maxRetries="
        + maxRetries
        + ", retryBackoff="
        + retryBackoff
        + ", leaseDuration="
        + leaseDuration
        + "]";
  }

  /**
   * WeasyPrint client settings.
   *
   * @param url base URL of the WeasyPrint REST service
   * @param username Basic authentication username
   * @param password Basic authentication password
   * @param rateLimitPerSecond maximum requests per second
   * @param warmup time over which the rate limit ramps up after start
   */
  public record WeasyPrint(
      @NotBlank String url,
      @Nullable String username,
      @Nullable String password,
      @DefaultValue("5") @Positive int rateLimitPerSecond,
      @DefaultValue("300s") Duration warmup) {

    @Override
    public String toString() {
      return "WeasyPrint[url="
          + url
          + ", usernameConfigured="
          + !(username != null && username.isBlank())
          + ", passwordConfigured="
          + !(password != null && password.isBlank())
          + ", rateLimitPerSecond="
          + rateLimitPerSecond
          + ", warmup="
          + warmup
          + "]";
    }
  }
}
