package de.bund.digitalservice.ris.pdf.changelog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class ChangelogTest {

  private static Changelog parse(String json) {
    return Changelog.parse(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  }

  @Nested
  class Parse {

    @Test
    @Issue("RISDEV-13410")
    void testWhenParseGivenAllFieldsThenTheyAreRead() {
      var changelog = parse("{\"changed\":[\"a\"],\"deleted\":[\"b\"],\"change_all\":true}");

      assertThat(changelog).isEqualTo(new Changelog(List.of("a"), List.of("b"), true));
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenParseGivenMissingAndUnknownFieldsThenDefaultsAreUsed() {
      var changelog = parse("{\"something\":{\"nested\":[1]}}");

      assertThat(changelog).isEqualTo(new Changelog(List.of(), List.of(), false));
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenParseGivenNoJsonObjectThenThrows() {
      assertThatThrownBy(() -> parse("[1]")).isInstanceOf(RisException.class);
    }
  }

  @Nested
  class OfChanged {

    @Test
    @Issue("RISDEV-13410")
    void testWhenOfChangedGivenDuplicatesAndUnsortedKeysThenUniqueAndSorted() {
      var changelog = Changelog.ofChanged(List.of("V1/B/B.pdf", "V1/A/A.pdf", "V1/B/B.pdf"));

      assertThat(changelog.changed()).containsExactly("V1/A/A.pdf", "V1/B/B.pdf");
    }
  }

  @Nested
  class ToJson {

    @Test
    @Issue("RISDEV-13410")
    void testWhenToJsonGivenOnlyChangedThenEmptyFieldsAreOmitted() {
      assertThat(Changelog.ofChanged(List.of("a")).toJson()).isEqualTo("{\"changed\":[\"a\"]}");
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenToJsonGivenChangeAllThenSnakeCaseFieldIsWritten() {
      assertThat(new Changelog(List.of(), List.of(), true).toJson())
          .isEqualTo("{\"change_all\":true}");
    }
  }
}
