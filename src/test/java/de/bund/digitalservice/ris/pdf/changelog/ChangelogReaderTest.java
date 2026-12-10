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

  private void givenChangelog(String json) {
    when(storageFactory.forBucket(bucket)).thenReturn(storage);
    when(storage.open(KEY.s3Key()))
        .thenReturn(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  }

  @Nested
  class Read {

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadGivenStoredChangelogThenItIsParsed() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\"],\"deleted\":[\"V1/C/C.xml\"]}");

      Changelog result = new ChangelogReader(storageFactory).read(bucket, KEY);

      assertThat(result.changed()).containsExactly("V1/A/A.xml");
      assertThat(result.deleted()).containsExactly("V1/C/C.xml");
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadGivenTruncatedJsonThenThrows() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\",");

      assertThatThrownBy(() -> new ChangelogReader(storageFactory).read(bucket, KEY))
          .isInstanceOf(RisException.class);
    }
  }
}
