package de.bund.digitalservice.ris.pdf.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration of the PDF service.
 *
 * @param buckets bucket per document type; only configured document types are processed
 * @param changelogPollInterval delay between input changelog scans
 * @param workerCount number of parallel PDF workers
 * @param weasyPrint WeasyPrint client settings
 * @param maxRetries retries after the first attempt
 * @param retryBackoff minimum delay between attempts of the same document
 * @param pdfChangelogInterval maximum delay until pending PDF paths are published
 * @param leaseDuration time after which a claimed job counts as orphaned
 */
@Validated
@ConfigurationProperties("ris.pdf")
public record PdfProperties(
    @NotNull @Valid Map<DocumentType, @Valid BucketConfig> buckets,
    @DefaultValue("30s") Duration changelogPollInterval,
    @DefaultValue("20") @Positive int workerCount,
    @DefaultValue @Valid WeasyPrint weasyPrint,
    @DefaultValue("3") int maxRetries,
    @DefaultValue("15m") Duration retryBackoff,
    @DefaultValue("5m") Duration pdfChangelogInterval,
    @DefaultValue("30m") Duration leaseDuration) {

  /**
   * WeasyPrint client settings.
   *
   * @param url base URL of the WeasyPrint REST service
   * @param rateLimitPerSecond maximum requests per second
   * @param warmup time over which the rate limit ramps up after start
   */
  public record WeasyPrint(
      String url,
      @DefaultValue("5") @Positive int rateLimitPerSecond,
      @DefaultValue("300s") Duration warmup) {}
}
