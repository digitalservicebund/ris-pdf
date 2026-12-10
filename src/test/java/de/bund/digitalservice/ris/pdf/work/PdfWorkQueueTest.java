package de.bund.digitalservice.ris.pdf.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnit;
import de.bund.digitalservice.ris.pdf.util.TestFixtures;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class PdfWorkQueueTest {

  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

  @Mock private PdfWorkRepository repository;
  @Mock private TransactionTemplate transactionTemplate;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private final DocumentationUnit documentationUnit = new DocumentationUnit(bucket, "V1/A/A.xml");
  private PdfWorkQueue queue;

  @BeforeEach
  void setUp() {
    var properties = TestFixtures.properties();
    queue =
        new PdfWorkQueue(
            repository,
            new RetryPolicy(properties),
            Clock.fixed(NOW, ZoneOffset.UTC),
            properties,
            transactionTemplate);
  }

  @Nested
  class Enqueue {

    @Test
    @Issue("RISDEV-13410")
    void testWhenEnqueueGivenNoPendingJobThenCreatesPendingJob() {
      when(repository.coalescePending(
              "bucket", "V1/", "V1/A/A.xml", "V1/changelogs/c1.json", NOW, PdfWorkStatus.PENDING))
          .thenReturn(0);

      queue.enqueue(documentationUnit, "V1/changelogs/c1.json");

      var captor = ArgumentCaptor.forClass(PdfWork.class);
      verify(repository).save(captor.capture());
      assertThat(captor.getValue().getStatus()).isEqualTo(PdfWorkStatus.PENDING);
      assertThat(captor.getValue().getSourceXmlKey()).isEqualTo("V1/A/A.xml");
      assertThat(captor.getValue().getLastInputEventKey()).isEqualTo("V1/changelogs/c1.json");
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenEnqueueGivenPendingJobThenMergesWithoutNewJob() {
      when(repository.coalescePending(
              anyString(), anyString(), anyString(), anyString(), any(), any()))
          .thenReturn(1);

      queue.enqueue(documentationUnit, "V1/changelogs/c2.json");

      verify(repository, never()).save(any());
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenEnqueueGivenChangelogAlreadyTakenOverThenIgnored() {
      when(repository.existsByBucketNameAndPrefixAndSourceXmlKeyAndLastInputEventKey(
              "bucket", "V1/", "V1/A/A.xml", "V1/changelogs/c1.json"))
          .thenReturn(true);

      queue.enqueue(documentationUnit, "V1/changelogs/c1.json");

      verify(repository, never()).save(any());
      verify(repository, never())
          .coalescePending(anyString(), anyString(), anyString(), anyString(), any(), any());
    }
  }

  @Nested
  class MarkFailed {

    private final UUID id = UUID.randomUUID();

    private PdfWork processingJob(int attempts) {
      PdfWork work = PdfWork.pending(bucket, "V1/A/A.xml", "c1", NOW);
      for (int i = 0; i < attempts; i++) {
        work.startAttempt(NOW, NOW.plusSeconds(60));
      }
      when(repository.findById(id)).thenReturn(Optional.of(work));
      return work;
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenMarkFailedGivenRetriesLeftThenPendingAgainAfterBackoff() {
      PdfWork work = processingJob(1);

      queue.markFailed(id, new IllegalStateException("boom"));

      assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.PENDING);
      assertThat(work.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(15 * 60));
      assertThat(work.getLastError()).contains("boom");
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenMarkFailedGivenRetriesExhaustedThenFailedForGood() {
      PdfWork work = processingJob(4);

      queue.markFailed(id, new IllegalStateException("boom"));

      assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.FAILED);
      assertThat(work.getCompletedAt()).isEqualTo(NOW);
    }

    @Test
    @Issue("RISDEV-13410")
    void testWhenMarkFailedGivenNewerPendingJobThenFailedInsteadOfSecondPending() {
      PdfWork work = processingJob(1);
      when(repository.existsByBucketNameAndPrefixAndSourceXmlKeyAndStatus(
              eq("bucket"), eq("V1/"), eq("V1/A/A.xml"), eq(PdfWorkStatus.PENDING)))
          .thenReturn(true);

      queue.markFailed(id, new IllegalStateException("boom"));

      assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.FAILED);
    }
  }
}
