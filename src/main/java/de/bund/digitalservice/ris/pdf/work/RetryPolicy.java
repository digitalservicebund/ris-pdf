package de.bund.digitalservice.ris.pdf.work;

import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Decides whether and when a failed document is attempted again. */
@Component
public class RetryPolicy {

  private final int maxRetries;
  private final Duration backoff;

  /**
   * Creates the policy from the service configuration.
   *
   * @param properties service configuration
   */
  public RetryPolicy(PdfProperties properties) {
    this.maxRetries = properties.maxRetries();
    this.backoff = properties.retryBackoff();
  }

  /**
   * Computes the earliest time of the next attempt.
   *
   * @param attemptCount number of attempts made so far, including the failed one
   * @param now time of the failure
   * @return the next attempt time, or empty if the retries are exhausted
   */
  public Optional<Instant> nextAttempt(int attemptCount, Instant now) {
    if (attemptCount > maxRetries) {
      return Optional.empty();
    }
    return Optional.of(now.plus(backoff));
  }
}
