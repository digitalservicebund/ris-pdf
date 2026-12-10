package de.bund.digitalservice.ris.pdf.work;

import static org.assertj.core.api.Assertions.assertThat;

import de.bund.digitalservice.ris.pdf.util.TestFixtures;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class RetryPolicyTest {

  private final RetryPolicy policy = new RetryPolicy(TestFixtures.properties());
  private final Instant now = Instant.parse("2026-12-10T10:00:00Z");

  @Nested
  class NextAttempt {

    @Test
    @Issue("RISDEV-13410")
    void testWhenNextAttemptGivenFirstFailureThenRetriesAfterBackoff() {
      assertThat(policy.nextAttempt(1, now)).contains(now.plusSeconds(15 * 60));
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenNextAttemptGivenThirdFailureThenStillRetries() {
      assertThat(policy.nextAttempt(3, now)).isPresent();
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenNextAttemptGivenFourthFailureThenRetriesAreExhausted() {
      assertThat(policy.nextAttempt(4, now)).isEmpty();
    }
  }
}
