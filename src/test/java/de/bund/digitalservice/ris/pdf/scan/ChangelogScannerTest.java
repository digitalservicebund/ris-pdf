package de.bund.digitalservice.ris.pdf.scan;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.changelog.BucketStateService;
import de.bund.digitalservice.ris.pdf.changelog.Changelog;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogDiscovery;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogKey;
import de.bund.digitalservice.ris.pdf.changelog.ChangelogReader;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.document.CanonicalDocumentResolver;
import de.bund.digitalservice.ris.pdf.document.DocumentCandidate;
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

  private static final ChangelogKey C1 = key("2026-10-20T04:00:00Z");
  private static final ChangelogKey C2 = key("2026-10-20T05:00:00Z");
  private static final ChangelogKey C3 = key("2026-10-20T06:00:00Z");

  @Mock private BucketRegistry registry;
  @Mock private BucketStateService bucketState;
  @Mock private ChangelogDiscovery discovery;
  @Mock private ChangelogReader reader;
  @Mock private FullBucketScanner fullBucketScanner;
  @Mock private PdfWorkQueue queue;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private ChangelogScanner scanner;

  private static ChangelogKey key(String timestamp) {
    return ChangelogKey.parse("V1/changelogs/" + timestamp + ".json").orElseThrow();
  }

  @BeforeEach
  void setUp() {
    scanner =
        new ChangelogScanner(
            registry,
            bucketState,
            discovery,
            reader,
            new CanonicalDocumentResolver(),
            fullBucketScanner,
            queue);
  }

  private void givenChangelogContent(ChangelogKey changelog, boolean changeAll, String... paths) {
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
    void testWhenScanGivenChangelogsThenQueuesDocumentsAndAdvancesCheckpointPerChangelog() {
      when(discovery.snapshot(bucket, Optional.empty())).thenReturn(List.of(C1, C2));
      givenChangelogContent(C1, false, "V1/A/A.xml");
      givenChangelogContent(C2, false, "V1/B/B.xml");

      scanner.scan(bucket);

      var order = inOrder(queue, bucketState);
      order.verify(queue).enqueue(new DocumentCandidate(bucket, "V1/A/A.xml"), C1.s3Key());
      order.verify(bucketState).advanceCheckpoint(bucket, C1.s3Key());
      order.verify(queue).enqueue(new DocumentCandidate(bucket, "V1/B/B.xml"), C2.s3Key());
      order.verify(bucketState).advanceCheckpoint(bucket, C2.s3Key());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenScanGivenAttachmentsAndImagesThenNothingIsQueued() {
      when(discovery.snapshot(bucket, Optional.empty())).thenReturn(List.of(C1));
      givenChangelogContent(C1, false, "V1/A/image.png", "V1/A/attachment.xml", "V1/A/A.pdf");

      scanner.scan(bucket);

      verify(queue, never()).enqueue(any(), anyString());
      verify(bucketState).advanceCheckpoint(bucket, C1.s3Key());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenScanGivenFailingChangelogThenCheckpointStaysAtLastCompleteOne() {
      when(discovery.snapshot(bucket, Optional.empty())).thenReturn(List.of(C1, C2, C3));
      givenChangelogContent(C1, false, "V1/A/A.xml");
      when(reader.read(any(), eq(C2))).thenThrow(new RisException("broken"));

      assertThatThrownBy(() -> scanner.scan(bucket)).isInstanceOf(RisException.class);

      verify(bucketState).advanceCheckpoint(bucket, C1.s3Key());
      verify(bucketState, never()).advanceCheckpoint(bucket, C2.s3Key());
      verify(bucketState, never()).advanceCheckpoint(bucket, C3.s3Key());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenScanGivenChangeAllThenFullScanAndCheckpointJumpsToNewestOfSnapshot() {
      when(discovery.snapshot(bucket, Optional.empty())).thenReturn(List.of(C1, C2, C3));
      givenChangelogContent(C1, true);

      scanner.scan(bucket);

      verify(fullBucketScanner).scanAll(bucket, C1.s3Key());
      verify(bucketState).advanceCheckpoint(bucket, C3.s3Key());
      verify(reader, never()).read(any(), eq(C2));
      verify(bucketState, never()).advanceCheckpoint(bucket, C1.s3Key());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenScanGivenNoNewChangelogsThenNothingHappens() {
      when(discovery.snapshot(bucket, Optional.empty())).thenReturn(List.of());

      scanner.scan(bucket);

      verify(bucketState, never()).advanceCheckpoint(any(), anyString());
    }
  }

  @Nested
  class ScanAll {

    @Test
    @Issue("RISDEV-13410")
    void testWhenScanAllGivenOneFailingBucketThenOtherBucketsAreStillScanned() {
      Bucket other = new Bucket(DocumentType.NORMS, "other", "V1/");
      when(registry.activeBuckets()).thenReturn(List.of(bucket, other));
      when(bucketState.checkpoint(bucket)).thenReturn(Optional.empty());
      when(bucketState.checkpoint(other)).thenReturn(Optional.empty());
      when(discovery.snapshot(bucket, Optional.empty())).thenThrow(new RisException("down"));
      when(discovery.snapshot(other, Optional.empty())).thenReturn(List.of());

      scanner.scanAll();

      verify(discovery).snapshot(other, Optional.empty());
    }
  }
}
