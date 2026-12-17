package de.bund.digitalservice.ris.pdf.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.util.TestFixtures;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
  class EnqueueAll {

    @Test
    @Issue("RISDEV-13410")
    void testEnqueueAll_noPendingJob_createsPendingJob() {
      when(repository.coalescePendingAll(
              "bucket", "V1/", Set.of("V1/A/A.xml"), "V1/changelogs/c1.json", NOW))
          .thenReturn(Set.of());

      queue.enqueueAll(bucket, List.of("V1/A/A.xml"), "V1/changelogs/c1.json");

      verify(repository)
          .saveAll(
              argThat(works -> {
                var work = works.iterator().next();
                assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.PENDING);
                assertThat(work.getSourceXmlKey()).isEqualTo("V1/A/A.xml");
                assertThat(work.getLastInputEventKey()).isEqualTo("V1/changelogs/c1.json");
                return true;
              }));
    }

    @Test
    @Issue("RISDEV-13410")
    void testEnqueueAll_pendingJob_mergesWithoutNewJob() {
      when(repository.coalescePendingAll(any(), any(), any(), any(), any()))
          .thenReturn(Set.of("V1/A/A.xml"));

      queue.enqueueAll(bucket, List.of("V1/A/A.xml"), "V1/changelogs/c2.json");

      verify(repository, never()).saveAll(any());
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
    void testMarkFailed_retriesLeft_pendingAgainAfterBackoff() {
      PdfWork work = processingJob(1);

      queue.markFailed(id, new IllegalStateException("boom"));

      assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.PENDING);
      assertThat(work.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(15 * 60));
      assertThat(work.getLastError()).contains("boom");
    }

    @Test
    @Issue("RISDEV-13410")
    void testMarkFailed_retriesExhausted_failedForGood() {
      PdfWork work = processingJob(4);

      queue.markFailed(id, new IllegalStateException("boom"));

      assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.FAILED);
      assertThat(work.getCompletedAt()).isEqualTo(NOW);
    }

    @Test
    @Issue("RISDEV-13410")
    void testMarkFailed_newerPendingJob_failedInsteadOfSecondPending() {
      PdfWork work = processingJob(1);
      when(repository.existsByBucketNameAndPrefixAndSourceXmlKeyAndStatus(
              "bucket", "V1/", "V1/A/A.xml", PdfWorkStatus.PENDING))
          .thenReturn(true);

      queue.markFailed(id, new IllegalStateException("boom"));

      assertThat(work.getStatus()).isEqualTo(PdfWorkStatus.FAILED);
    }
  }
}
