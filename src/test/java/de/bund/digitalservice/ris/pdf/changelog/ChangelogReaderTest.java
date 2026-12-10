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
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class ChangelogReaderTest {

  private static final String C1 = "V1/changelogs/2026-10-20T04:40:59.100Z.json";
  private static final String C2_NORMS = "V1/changelogs/2026-10-20T04:40:59.200Z-norms.json";
  private static final String C2_PDF = "V1/changelogs/2026-10-20T04:40:59.200Z-pdf.json";
  private static final String C3 = "V1/changelogs/2026-10-21T00:00:00Z.json";

  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");

  @Nested
  class Snapshot {

    @Test
    @Issue("RISDEV-13410")
    void testWhenSnapshotGivenNoCheckpointThenAllChangelogsInS3KeyOrder() {
      String nonstandardJsonKey = "V1/changelogs/not-a-timestamp.json";
      when(storageFactory.forBucket(bucket)).thenReturn(storage);
      when(storage.listKeys("V1/changelogs/", Optional.empty()))
          .thenReturn(
              Stream.of(C1, C2_NORMS, C2_PDF, C3, nonstandardJsonKey, "V1/changelogs/readme.txt"));

      var result = new ChangelogReader(storageFactory).snapshot(bucket, Optional.empty());

      assertThat(result).containsExactly(C1, C2_NORMS, C2_PDF, C3, nonstandardJsonKey);
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenSnapshotGivenCheckpointThenOnlyLaterChangelogs() {
      when(storageFactory.forBucket(bucket)).thenReturn(storage);
      when(storage.listKeys("V1/changelogs/", Optional.of(C2_NORMS))).thenReturn(Stream.of(C3));

      var result = new ChangelogReader(storageFactory).snapshot(bucket, Optional.of(C2_NORMS));

      assertThat(result).containsExactly(C3);
    }
  }

  private void givenChangelog(String json) {
    when(storageFactory.forBucket(bucket)).thenReturn(storage);
    when(storage.open(C1))
        .thenReturn(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  }

  @Nested
  class Read {

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadGivenStoredChangelogThenItIsParsed() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\"],\"deleted\":[\"V1/C/C.xml\"]}");

      Changelog result = new ChangelogReader(storageFactory).read(bucket, C1);

      assertThat(result.changed()).containsExactly("V1/A/A.xml");
      assertThat(result.deleted()).containsExactly("V1/C/C.xml");
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenReadGivenTruncatedJsonThenThrows() {
      givenChangelog("{\"changed\":[\"V1/A/A.xml\",");

      assertThatThrownBy(() -> new ChangelogReader(storageFactory).read(bucket, C1))
          .isInstanceOf(RisException.class);
    }
  }
}
