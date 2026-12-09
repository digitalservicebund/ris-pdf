package de.bund.digitalservice.ris.pdf.common.api;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the shared {@link Clock} bean used for time-dependent operations across the application.
 */
@Configuration
public class ClockConfig {

  /**
   * Provides the UTC clock used by time-dependent application components.
   *
   * @return the shared UTC clock
   */
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }
}
