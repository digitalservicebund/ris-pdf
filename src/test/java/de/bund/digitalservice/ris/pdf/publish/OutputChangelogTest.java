package de.bund.digitalservice.ris.pdf.publish;

import static org.assertj.core.api.Assertions.assertThat;

import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class OutputChangelogTest {

  @Nested
  class Of {

    @Test
    @Issue("RISDEV-13410")
    void testWhenOfGivenDuplicatesAndUnsortedKeysThenUniqueAndSorted() {
      var changelog = OutputChangelog.of(List.of("V1/B/B.pdf", "V1/A/A.pdf", "V1/B/B.pdf"));

      assertThat(changelog.changed()).containsExactly("V1/A/A.pdf", "V1/B/B.pdf");
    }
  }
}
