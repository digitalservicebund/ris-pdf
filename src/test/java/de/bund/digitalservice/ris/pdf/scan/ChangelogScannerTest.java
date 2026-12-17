package de.bund.digitalservice.ris.pdf.scan;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.changelog.BucketStateService;
import de.bund.digitalservice.ris.pdf.changelog.Changelog;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogReader;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnitResolver;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class ChangelogScannerTest {

  private static final String C1 = "V1/changelogs/2026-10-20T04:00:00Z.json";
  private static final String C2 = "V1/changelogs/2026-10-20T05:00:00Z.json";
  private static final String C3 = "V1/changelogs/2026-10-20T06:00:00Z.json";

  @Mock private BucketRegistry registry;
  @Mock private BucketStateService bucketState;
  @Mock private ChangelogReader reader;
  @Mock private FullBucketScanner fullBucketScanner;
  @Mock private PdfWorkQueue queue;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private ChangelogScanner scanner;

  @BeforeEach
  void setUp() {
    scanner =
        new ChangelogScanner(
            registry,
            bucketState,
            reader,
            new DocumentationUnitResolver(),
            fullBucketScanner,
            queue);
  }

  private void givenChangelogContent(String changelog, boolean changeAll, String... paths) {
    when(reader.read(any(), eq(changelog)))
        .thenReturn(new Changelog(List.of(paths), List.of(), changeAll));
  }

  @Nested
  class Scan {

    @BeforeEach
    void checkpoint() {
      when(bucketState.checkpoint(bucket)).thenReturn(Optional.empty());
    }

    @Test
    @Issue("RISDEV-13410")
    void testScan_changelogs_queuesDocumentsAndAdvancesCheckpointPerChangelog() {
      when(reader.snapshot(bucket, null)).thenReturn(List.of(C1, C2));
      givenChangelogContent(C1, false, "A/A.xml");
      givenChangelogContent(C2, false, "B/B.xml");

      scanner.scan(bucket);

      var order = inOrder(queue, bucketState);
      order.verify(queue).enqueueAll(bucket, List.of("V1/A/A.xml"), C1);
      order.verify(bucketState).advanceCheckpoint(bucket, C1);
      order.verify(queue).enqueueAll(bucket, List.of("V1/B/B.xml"), C2);
      order.verify(bucketState).advanceCheckpoint(bucket, C2);
    }

    @Test
    @Issue("RISDEV-13410")
    void testScan_manyEntries_enqueuesInBatches() {
      when(reader.snapshot(bucket, null)).thenReturn(List.of(C1));
      int total = PdfWorkQueue.ENQUEUE_BATCH_SIZE + 1;
      String[] paths = new String[total];
      for (int i = 0; i < total; i++) {
        paths[i] = "D" + i + "/D" + i + ".xml";
      }
      givenChangelogContent(C1, false, paths);

      scanner.scan(bucket);

      verify(queue)
          .enqueueAll(
              eq(bucket),
              argThat(units -> units.size() == PdfWorkQueue.ENQUEUE_BATCH_SIZE),
              eq(C1));
      verify(queue).enqueueAll(eq(bucket), argThat(units -> units.size() == 1), eq(C1));
    }

    @Test
    @Issue("RISDEV-13410")
    void testScan_attachmentsAndImages_nothingIsQueued() {
      when(reader.snapshot(bucket, null)).thenReturn(List.of(C1));
      givenChangelogContent(C1, false, "A/image.png", "A/attachment.xml", "A/A.pdf");

      scanner.scan(bucket);

      verify(queue, never()).enqueueAll(any(), any(), anyString());
      verify(bucketState).advanceCheckpoint(bucket, C1);
    }

    @Test
    @Issue("RISDEV-13410")
    void testScan_failingChangelog_checkpointStaysAtLastCompleteOne() {
      when(reader.snapshot(bucket, null)).thenReturn(List.of(C1, C2, C3));
      givenChangelogContent(C1, false, "A/A.xml");
      when(reader.read(any(), eq(C2))).thenThrow(new RisException("broken"));

      assertThatThrownBy(() -> scanner.scan(bucket)).isInstanceOf(RisException.class);

      verify(bucketState).advanceCheckpoint(bucket, C1);
      verify(bucketState, never()).advanceCheckpoint(bucket, C2);
      verify(bucketState, never()).advanceCheckpoint(bucket, C3);
    }

    @Test
    @Issue("RISDEV-13410")
    void testScan_changeAll_fullScanAndCheckpointJumpsToLastSnapshotKey() {
      when(reader.snapshot(bucket, null)).thenReturn(List.of(C1, C2, C3));
      givenChangelogContent(C1, true);

      scanner.scan(bucket);

      verify(fullBucketScanner).scanAll(bucket, C1);
      verify(bucketState).advanceCheckpoint(bucket, C3);
      verify(reader, never()).read(any(), eq(C2));
      verify(bucketState, never()).advanceCheckpoint(bucket, C1);
    }

    @Test
    @Issue("RISDEV-13410")
    void testScan_noNewChangelogs_nothingHappens() {
      when(reader.snapshot(bucket, null)).thenReturn(List.of());

      scanner.scan(bucket);

      verify(bucketState, never()).advanceCheckpoint(any(), anyString());
    }
  }

  @Nested
  class ScanAll {

    @Test
    @Issue("RISDEV-13410")
    void testScanAll_oneFailingBucket_otherBucketsAreStillScanned() {
      Bucket other = new Bucket(DocumentType.NORMS, "other", "V1/");
      when(registry.activeBuckets()).thenReturn(List.of(bucket, other));
      when(bucketState.checkpoint(bucket)).thenReturn(Optional.empty());
      when(bucketState.checkpoint(other)).thenReturn(Optional.empty());
      when(reader.snapshot(bucket, null)).thenThrow(new NullPointerException("unexpected failure"));
      when(reader.snapshot(other, null)).thenReturn(List.of());

      scanner.scanAll();

      verify(reader).snapshot(other, null);
    }
  }
}
