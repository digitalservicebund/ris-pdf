package de.bund.digitalservice.ris.pdf.render;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import java.nio.charset.StandardCharsets;
import lombok.CustomLog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Converts HTML to PDF/A-2a through the WeasyPrint REST service. */
@Component
@CustomLog
public class WeasyPrintClient {

  private final RestClient restClient;
  private final WeasyPrintRateLimiter rateLimiter;

  /**
   * Creates the client.
   *
   * @param properties service configuration
   * @param rateLimiter limiter applied to every request
   */
  @Autowired
  public WeasyPrintClient(PdfProperties properties, WeasyPrintRateLimiter rateLimiter) {
    this(RestClient.builder(), properties, rateLimiter);
  }

  WeasyPrintClient(
      RestClient.Builder builder, PdfProperties properties, WeasyPrintRateLimiter rateLimiter) {
    var config = properties.weasyPrint();
    this.restClient =
        builder
            .baseUrl(config.url())
            .defaultHeaders(headers -> headers.setBasicAuth(config.username(), config.password()))
            .build();
    this.rateLimiter = rateLimiter;
  }

  /**
   * Converts a HTML document to PDF/A-2a. Blocks while the rate limit is exhausted.
   *
   * @param html HTML document
   * @return the PDF
   * @throws RisException if the service fails or returns no content
   */
  public byte[] toPdfA2a(String html) {
    double waited = rateLimiter.acquire();
    log.atDebug("render.weasy-print-client.request-started")
        .addMdcArgument(LoggingKeys.WAIT_TIME_SECONDS, waited)
        .log("Sending request to WeasyPrint after waiting {}s.");
    byte[] pdf;
    try {
      pdf =
          restClient
              .post()
              .uri(uri ->
                  uri.path("/convert/html")
                      .queryParam("pdf_variant", "pdf/a-2a")
                      .queryParam("custom_metadata", true)
                      .build())
              .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
              .accept(MediaType.APPLICATION_PDF)
              .body(html)
              .retrieve()
              .body(byte[].class);
    } catch (RestClientException e) {
      throw new RisException("WeasyPrint request failed", e);
    }
    if (pdf == null || pdf.length == 0) {
      throw new RisException("WeasyPrint returned an empty PDF");
    }
    return pdf;
  }
}
