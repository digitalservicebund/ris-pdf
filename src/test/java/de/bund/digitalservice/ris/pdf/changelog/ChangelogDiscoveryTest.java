package de.bund.digitalservice.ris.pdf.changelog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class ChangelogDiscoveryTest {

  private static final String C1 = "V1/changelogs/2026-10-20T04:40:59.100Z.json";
  private static final String C2_NORMS = "V1/changelogs/2026-10-20T04:40:59.200Z-norms.json";
  private static final String C2_PDF = "V1/changelogs/2026-10-20T04:40:59.200Z-pdf.json";
  private static final String C3 = "V1/changelogs/2026-10-21T00:00:00Z.json";

  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;

  private final Bucket bucket = new Bucket(DocumentType.NORMS, "bucket", "V1/");
  private ChangelogDiscovery discovery;

  @BeforeEach
  void setUp() {
    discovery = new ChangelogDiscovery(storageFactory);
    lenient().when(storageFactory.forBucket(bucket)).thenReturn(storage);
  }

  @Nested
  class Snapshot {

    @Test
    @Issue("RISDEV-13410")
    void testWhenSnapshotGivenNoCheckpointThenAllInputChangelogsInChronologicalOrder() {
      when(storage.listKeys("V1/changelogs/", Optional.empty()))
          .thenReturn(Stream.of(C3, "V1/changelogs/readme.txt", C2_PDF, C2_NORMS, C1));

      var result = discovery.snapshot(bucket, Optional.empty());

      assertThat(result).extracting(ChangelogKey::s3Key).containsExactly(C1, C2_NORMS, C3);
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenSnapshotGivenCheckpointThenOnlyLaterChangelogs() {
      when(storage.listKeys("V1/changelogs/", Optional.of(C2_NORMS))).thenReturn(Stream.of(C3));

      var result = discovery.snapshot(bucket, Optional.of(C2_NORMS));

      assertThat(result).extracting(ChangelogKey::s3Key).containsExactly(C3);
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenSnapshotGivenInvalidCheckpointThenThrows() {
      assertThatThrownBy(() -> discovery.snapshot(bucket, Optional.of("garbage")))
          .isInstanceOf(RisException.class);
    }
  }
}
