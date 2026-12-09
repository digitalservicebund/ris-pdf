package de.bund.digitalservice.ris.pdf.common.api;

import static de.bund.digitalservice.ris.pdf.common.api.DateTimeUtils.RUN_ID_DATE_TIME_FORMATTER;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.Getter;
import org.springframework.stereotype.Component;

/**
 * Each application run gets assigned a unique runId that is globally available and immutable. It is
 * used to associate logs and entities with a corresponding application run.
 */
@Component
public class RunIdProvider {
  @Getter private final String runId;

  public RunIdProvider(Clock clock) {
    this.runId = LocalDateTime.now(clock).format(RUN_ID_DATE_TIME_FORMATTER);
  }
}
