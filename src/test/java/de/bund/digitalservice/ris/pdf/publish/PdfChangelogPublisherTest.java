package de.bund.digitalservice.ris.pdf.publish;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class PdfChangelogPublisherTest {

  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00.123Z");

  @Mock private BucketRegistry registry;
  @Mock private PdfWorkQueue queue;
  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private PdfChangelogPublisher publisher;

  @BeforeEach
  void setUp() {
    publisher =
        new PdfChangelogPublisher(
            registry, queue, storageFactory, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private PdfWork uploaded(String sourceKey) {
    PdfWork work = PdfWork.pending(bucket, sourceKey, "c1", NOW);
    ReflectionTestUtils.setField(work, "id", UUID.randomUUID());
    return work;
  }

  @Nested
  class Flush {

    @Test
    @Issue("RISDEV-13410")
    void testWhenFlushGivenUploadedPdfsThenWritesSortedChangelogAndMarksJobsDone() {
      PdfWork b = uploaded("V1/B/B.xml");
      PdfWork a = uploaded("V1/A/A.xml");
      when(queue.findUploaded(bucket)).thenReturn(List.of(b, a));
      when(storageFactory.forBucket(bucket)).thenReturn(storage);

      publisher.flush(bucket);

      verify(storage)
          .putChangelog(
              "V1/changelogs/2026-12-10T10:00:00.123Z-pdf.json",
              "{\"changed\":[\"V1/A/A.pdf\",\"V1/B/B.pdf\"]}");
      verify(queue).markDone(List.of(b.getId(), a.getId()));
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenFlushGivenNothingUploadedThenNothingIsWritten() {
      when(queue.findUploaded(bucket)).thenReturn(List.of());

      publisher.flush(bucket);

      verify(storageFactory, never()).forBucket(any());
      verify(queue, never()).markDone(any());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenFlushGivenWriteFailureThenJobsStayUploaded() {
      when(queue.findUploaded(bucket)).thenReturn(List.of(uploaded("V1/A/A.xml")));
      when(storageFactory.forBucket(bucket)).thenReturn(storage);
      doThrow(new RisException("S3 down")).when(storage).putChangelog(anyString(), anyString());

      assertThatThrownBy(() -> publisher.flush(bucket)).isInstanceOf(RisException.class);

      verify(queue, never()).markDone(any());
    }
  }

  @Nested
  class FlushIfIdle {

    @Test
    @Issue("RISDEV-13410")
    void testWhenFlushIfIdleGivenOpenWorkThenNothingIsPublished() {
      when(queue.hasOpenWork(bucket)).thenReturn(true);

      publisher.flushIfIdle(bucket);

      verify(queue, never()).findUploaded(any());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenFlushIfIdleGivenNoOpenWorkThenPublishes() {
      when(queue.hasOpenWork(bucket)).thenReturn(false);
      when(queue.findUploaded(bucket)).thenReturn(List.of());

      publisher.flushIfIdle(bucket);

      verify(queue).findUploaded(bucket);
    }
  }

  @Nested
  class FlushAll {

    @Test
    @Issue("RISDEV-13410")
    void testWhenFlushAllGivenFailingBucketThenOtherBucketsAreStillPublished() {
      Bucket other = new Bucket(DocumentType.NORMS, "other", "V1/");
      when(registry.activeBuckets()).thenReturn(List.of(bucket, other));
      when(queue.findUploaded(bucket)).thenThrow(new RisException("db"));
      when(queue.findUploaded(other)).thenReturn(List.of());

      publisher.flushAll();

      verify(queue).findUploaded(other);
    }
  }
}
