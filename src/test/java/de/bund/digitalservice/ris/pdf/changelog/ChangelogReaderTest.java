package de.bund.digitalservice.ris.pdf.changelog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class ChangelogReaderTest {

  private static final ChangelogKey KEY =
      ChangelogKey.parse("V1/changelogs/2026-10-20T04:40:59Z.json").orElseThrow();

  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private ChangelogReader reader;

  @BeforeEach
  void setUp() {
    reader = new ChangelogReader(storageFactory);
    when(storageFactory.forBucket(bucket)).thenReturn(storage);
  }

  private void givenChangelog(String json) {
    when(storage.open(KEY.s3Key()))
        .thenReturn(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  }

  @Nested
  class ReadChanged {

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadChangedGivenChangedAndDeletedThenOnlyChangedIsReported() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\",\"V1/B/B.xml\"],\"deleted\":[\"V1/C/C.xml\"]}");
      List<String> paths = new ArrayList<>();

      boolean changeAll = reader.readChanged(bucket, KEY, paths::add);

      assertThat(paths).containsExactly("V1/A/A.xml", "V1/B/B.xml");
      assertThat(changeAll).isFalse();
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadChangedGivenChangeAllThenFlagIsReturned() {
      givenChangelog("{\"change_all\":true}");

      assertThat(reader.readChanged(bucket, KEY, path -> {})).isTrue();
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadChangedGivenChangeAllAfterChangedThenBothAreHandled() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\"],\"change_all\":true}");
      List<String> paths = new ArrayList<>();

      boolean changeAll = reader.readChanged(bucket, KEY, paths::add);

      assertThat(paths).containsExactly("V1/A/A.xml");
      assertThat(changeAll).isTrue();
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadChangedGivenTruncatedJsonThenThrows() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\",");

      assertThatThrownBy(() -> reader.readChanged(bucket, KEY, path -> {}))
          .isInstanceOf(RisException.class);
    }
  }
}
