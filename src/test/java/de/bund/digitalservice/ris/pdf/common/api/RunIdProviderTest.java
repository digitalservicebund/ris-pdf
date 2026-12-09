package de.bund.digitalservice.ris.pdf.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith({MockitoExtension.class})
@Epic("RISDEV-9854")
class RunIdProviderTest {

  private final Clock clock = Clock.fixed(Instant.parse("2026-08-24T11:54:40Z"), ZoneId.of("UTC"));

  @Test
  @Issue("RISDEV-13410")
  void testWhenGetRunIdGivenFixedClockAndRunnerThenReturnsExpectedFormat() {
    RunIdProvider runIdProvider = new RunIdProvider(clock);
    assertThat(runIdProvider.getRunId()).isEqualTo("2026-08-24_11:54:40");
  }
}
