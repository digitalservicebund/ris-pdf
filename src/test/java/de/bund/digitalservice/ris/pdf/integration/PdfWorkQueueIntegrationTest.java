package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import de.bund.digitalservice.ris.pdf.work.PdfWorkStatus;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Epic("RISDEV-9854")
class PdfWorkQueueIntegrationTest extends BaseIntegrationTest {

  private static final String SOURCE = "V1/A/A.xml";

  @Autowired private PdfWorkQueue queue;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, BUCKET, "V1/");

  private long count(PdfWorkStatus status) {
    return pdfWorkRepository.findAll().stream().filter(work -> work.getStatus() == status).count();
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueueAll_sameDocumentationUnitTwice_onePendingJob() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    queue.enqueueAll(bucket, List.of(SOURCE), "c2");

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(pdfWorkRepository.findAll().getFirst().getLastInputEventKey()).isEqualTo("c2");
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueueAll_mixedBatch_mergesIntoPendingAndCreatesNew() {
    queue.enqueueAll(bucket, List.of("V1/B/B.xml"), "c1");

    queue.enqueueAll(bucket, List.of("V1/B/B.xml", "V1/D/D.xml", "V1/D/D.xml"), "c2");

    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getSourceXmlKey, PdfWork::getLastInputEventKey)
        .containsExactlyInAnyOrder(tuple("V1/B/B.xml", "c2"), tuple("V1/D/D.xml", "c2"));
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueue_documentationUnitInProcessing_newPendingJobWaitsForIt() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    PdfWork claimed = queue.claimNext().orElseThrow();
    queue.enqueueAll(bucket, List.of(SOURCE), "c2");

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(queue.claimNext()).isEmpty();

    queue.markUploaded(claimed.getId(), "fingerprint");

    assertThat(queue.claimNext()).isPresent();
  }

  @Test
  @Issue("RISDEV-13410")
  void testClaim_expiredLease_jobIsClaimedAgain() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    queue.claimNext();
    advanceClock(Duration.ofHours(1));

    PdfWork reclaimed = queue.claimNext().orElseThrow();

    assertThat(reclaimed.getAttemptCount()).isEqualTo(2);
  }

  @Test
  @Issue("RISDEV-13410")
  void testClaim_expiredLeaseAfterTwentyAttempts_failsJob() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    PdfWork work = queue.claimNext().orElseThrow();
    for (int attempt = 1; attempt < 20; attempt++) {
      advanceClock(Duration.ofHours(1));
      work = queue.claimNext().orElseThrow();
    }

    advanceClock(Duration.ofHours(1));

    queue.claimNext();
    PdfWork failed = pdfWorkRepository.findAll().getFirst();

    assertThat(work.getAttemptCount()).isEqualTo(20);
    assertThat(failed.getAttemptCount()).isEqualTo(20);
    assertThat(failed.getStatus()).isEqualTo(PdfWorkStatus.FAILED);
  }

  @Test
  @Issue("RISDEV-13410")
  void testMarkFailed_retryLeft_jobWaitsForBackoffAndIsNotOpenWork() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    UUID id = queue.claimNext().orElseThrow().getId();

    queue.markFailed(id, new IllegalStateException("boom"));

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(queue.claimNext()).isEmpty();
    assertThat(queue.hasOpenWork(bucket)).isFalse();
  }

  @Test
  @Issue("RISDEV-13410")
  void testMarkFailed_allRetriesUsed_failedAndLaterRequestCreatesNewJob() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    for (int attempt = 1; attempt <= 4; attempt++) {
      UUID id = queue.claimNext().orElseThrow().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      advanceClock(Duration.ofMinutes(16));
    }

    assertThat(count(PdfWorkStatus.FAILED)).isEqualTo(1);

    queue.enqueueAll(bucket, List.of(SOURCE), "c2");

    assertThat(count(PdfWorkStatus.FAILED)).isEqualTo(1);
    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueue_newChangelogArrivesAfterTwoFailures_retriesAreReset() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claimNext().orElseThrow().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      advanceClock(Duration.ofMinutes(16));
    }

    queue.enqueueAll(bucket, List.of(SOURCE), "c2");

    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claimNext().orElseThrow().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      advanceClock(Duration.ofMinutes(16));
    }

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(count(PdfWorkStatus.FAILED)).isZero();
    assertThat(pdfWorkRepository.findAll().getFirst().getAttemptCount()).isEqualTo(2);
    assertThat(pdfWorkRepository.findAll().getFirst().getLastInputEventKey()).isEqualTo("c2");
  }

  @Test
  @Issue("RISDEV-13410")
  void testMarkDone_uploadedJobs_theyAreNoLongerListed() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    UUID id = queue.claimNext().orElseThrow().getId();
    queue.markUploaded(id, "fingerprint");

    assertThat(queue.findUploaded(bucket)).hasSize(1);

    queue.markDone(List.of(id));

    assertThat(queue.findUploaded(bucket)).isEmpty();
    assertThat(count(PdfWorkStatus.DONE)).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testMarkSkippedUnchanged_whenJobIsSkipped_thenItIsNotPublished() {
    queue.enqueueAll(bucket, List.of(SOURCE), "c1");
    UUID id = queue.claimNext().orElseThrow().getId();

    queue.markSkippedUnchanged(id, "fingerprint");

    assertThat(count(PdfWorkStatus.SKIPPED_UNCHANGED)).isEqualTo(1);
    assertThat(queue.latestHtmlFingerprint(bucket, SOURCE)).contains("fingerprint");
    assertThat(queue.findUploaded(bucket)).isEmpty();
    assertThat(queue.hasOpenWork(bucket)).isFalse();
  }
}
