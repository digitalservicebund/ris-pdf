package de.bund.digitalservice.ris.pdf.changelog;

import static org.assertj.core.api.Assertions.assertThat;

import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Epic("RISDEV-9854")
class ChangelogKeyTest {

  @Test
  @Issue("RISDEV-13410")
  void testWhenParseGivenPlainTimestampThenNoSuffix() {
    var key = ChangelogKey.parse("V1/changelogs/2026-10-20T04:40:59.119355592Z.json").orElseThrow();

    assertThat(key.suffix()).isNull();
    assertThat(key.isPdfChangelog()).isFalse();
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenParseGivenSuffixThenSuffixIsKept() {
    var key =
        ChangelogKey.parse("V1/changelogs/2026-10-20T04:40:59.119355592Z-norms.json").orElseThrow();

    assertThat(key.suffix()).isEqualTo("norms");
    assertThat(key.isPdfChangelog()).isFalse();
  }

  @ParameterizedTest
  @Issue("RISDEV-13410")
  @ValueSource(
      strings = {
        "V1/changelogs/2026-10-20T04:40:59Z-pdf.json",
        "V1/changelogs/2026-10-20T04:40:59.1Z-norms-pdf.json"
      })
  void testWhenParseGivenPdfSuffixThenIsPdfChangelog(String s3Key) {
    assertThat(ChangelogKey.parse(s3Key).orElseThrow().isPdfChangelog()).isTrue();
  }

  @ParameterizedTest
  @Issue("RISDEV-13410")
  @ValueSource(strings = {"V1/changelogs/foo.json", "V1/changelogs/2026-10-20T04:40:59Z.txt", ""})
  void testWhenParseGivenNonChangelogNameThenEmpty(String s3Key) {
    assertThat(ChangelogKey.parse(s3Key)).isEmpty();
  }

  private static ChangelogKey parse(String key) {
    return ChangelogKey.parse(key).orElseThrow();
  }
}
