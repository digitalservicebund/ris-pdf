package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnit;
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
  private final DocumentationUnit documentationUnit = new DocumentationUnit(bucket, SOURCE);

  private long count(PdfWorkStatus status) {
    return pdfWorkRepository.findAll().stream().filter(work -> work.getStatus() == status).count();
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueue_sameDocumentationUnitTwice_onePendingJob() {
    queue.enqueue(documentationUnit, "c1");
    queue.enqueue(documentationUnit, "c2");

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(pdfWorkRepository.findAll().getFirst().getLastInputEventKey()).isEqualTo("c2");
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueue_sameChangelogAgain_noNewJob() {
    queue.enqueue(documentationUnit, "c1");
    queue.claimNext();
    queue.enqueue(documentationUnit, "c1");

    assertThat(count(PdfWorkStatus.PENDING)).isZero();
    assertThat(count(PdfWorkStatus.PROCESSING)).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueue_documentationUnitInProcessing_newPendingJobWaitsForIt() {
    queue.enqueue(documentationUnit, "c1");
    PdfWork claimed = queue.claimNext().orElseThrow();
    queue.enqueue(documentationUnit, "c2");

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(queue.claimNext()).isEmpty();

    queue.markUploaded(claimed.getId(), "fingerprint");

    assertThat(queue.claimNext()).isPresent();
  }

  @Test
  @Issue("RISDEV-13410")
  void testClaim_expiredLease_jobIsClaimedAgain() {
    queue.enqueue(documentationUnit, "c1");
    queue.claimNext();
    advanceClock(Duration.ofHours(1));

    PdfWork reclaimed = queue.claimNext().orElseThrow();

    assertThat(reclaimed.getAttemptCount()).isEqualTo(2);
  }

  @Test
  @Issue("RISDEV-13410")
  void testClaim_expiredLeaseAfterTwentyAttempts_failsJobAndClaimsNextDueWork() {
    queue.enqueue(documentationUnit, "c1");
    PdfWork work = queue.claimNext().orElseThrow();
    for (int attempt = 1; attempt < 20; attempt++) {
      advanceClock(Duration.ofHours(1));
      work = queue.claimNext().orElseThrow();
    }

    advanceClock(Duration.ofHours(1));
    DocumentationUnit nextUnit = new DocumentationUnit(bucket, "V1/B/B.xml");
    queue.enqueue(nextUnit, "c2");

    PdfWork nextWork = queue.claimNext().orElseThrow();
    PdfWork failed = pdfWorkRepository.findAll().getFirst();

    assertThat(work.getAttemptCount()).isEqualTo(20);
    assertThat(failed.getAttemptCount()).isEqualTo(20);
    assertThat(failed.getStatus()).isEqualTo(PdfWorkStatus.FAILED);
    assertThat(nextWork.getSourceXmlKey()).isEqualTo(nextUnit.sourceXmlKey());
    assertThat(nextWork.getAttemptCount()).isEqualTo(1);
    assertThat(queue.hasOpenWork(bucket)).isTrue();
  }

  @Test
  @Issue("RISDEV-13410")
  void testMarkFailed_retryLeft_jobWaitsForBackoffAndIsNotOpenWork() {
    queue.enqueue(documentationUnit, "c1");
    UUID id = queue.claimNext().orElseThrow().getId();

    queue.markFailed(id, new IllegalStateException("boom"));

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(queue.claimNext()).isEmpty();
    assertThat(queue.hasOpenWork(bucket)).isFalse();
  }

  @Test
  @Issue("RISDEV-13410")
  void testMarkFailed_allRetriesUsed_failedAndLaterRequestCreatesNewJob() {
    queue.enqueue(documentationUnit, "c1");
    for (int attempt = 1; attempt <= 4; attempt++) {
      UUID id = queue.claimNext().orElseThrow().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      advanceClock(Duration.ofMinutes(16));
    }

    assertThat(count(PdfWorkStatus.FAILED)).isEqualTo(1);

    queue.enqueue(documentationUnit, "c2");

    assertThat(count(PdfWorkStatus.FAILED)).isEqualTo(1);
    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testEnqueue_newChangelogArrivesAfterTwoFailures_retriesAreReset() {
    queue.enqueue(documentationUnit, "c1");
    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claimNext().orElseThrow().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      advanceClock(Duration.ofMinutes(16));
    }

    queue.enqueue(documentationUnit, "c2");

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
    queue.enqueue(documentationUnit, "c1");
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
    queue.enqueue(documentationUnit, "c1");
    UUID id = queue.claimNext().orElseThrow().getId();

    queue.markSkippedUnchanged(id, "fingerprint");

    assertThat(count(PdfWorkStatus.SKIPPED_UNCHANGED)).isEqualTo(1);
    assertThat(queue.latestHtmlFingerprint(bucket, SOURCE)).contains("fingerprint");
    assertThat(queue.findUploaded(bucket)).isEmpty();
    assertThat(queue.hasOpenWork(bucket)).isFalse();
  }
}
