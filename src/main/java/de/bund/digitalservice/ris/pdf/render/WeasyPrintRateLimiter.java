package de.bund.digitalservice.ris.pdf.render;

import com.google.common.util.concurrent.RateLimiter;
import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import org.springframework.stereotype.Component;

/** Limits requests to the WeasyPrint service, ramping up slowly after start. */
@Component
public class WeasyPrintRateLimiter {

  private final RateLimiter rateLimiter;

  /**
   * Creates the limiter.
   *
   * @param properties service configuration
   */
  public WeasyPrintRateLimiter(PdfProperties properties) {
    var weasyPrint = properties.weasyPrint();
    this.rateLimiter = RateLimiter.create(weasyPrint.rateLimitPerSecond(), weasyPrint.warmup());
  }

  /**
   * Blocks until a request may be sent.
   *
   * @return seconds spent waiting
   */
  public double acquire() {
    return rateLimiter.acquire();
  }
}
