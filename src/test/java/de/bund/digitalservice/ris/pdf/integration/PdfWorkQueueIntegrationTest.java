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
  void testWhenEnqueueGivenSameDocumentationUnitTwiceThenOnePendingJob() {
    queue.enqueue(documentationUnit, "c1");
    queue.enqueue(documentationUnit, "c2");

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(pdfWorkRepository.findAll().getFirst().getLastInputEventKey()).isEqualTo("c2");
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenEnqueueGivenSameChangelogAgainThenNoNewJob() {
    queue.enqueue(documentationUnit, "c1");
    queue.claim(10);
    queue.enqueue(documentationUnit, "c1");

    assertThat(count(PdfWorkStatus.PENDING)).isZero();
    assertThat(count(PdfWorkStatus.PROCESSING)).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenEnqueueGivenDocumentationUnitInProcessingThenNewPendingJobWaitsForIt() {
    queue.enqueue(documentationUnit, "c1");
    List<PdfWork> claimed = queue.claim(10);
    queue.enqueue(documentationUnit, "c2");

    assertThat(claimed).hasSize(1);
    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(queue.claim(10)).isEmpty();

    queue.markUploaded(claimed.getFirst().getId());

    assertThat(queue.claim(10)).hasSize(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenClaimGivenExpiredLeaseThenJobIsClaimedAgain() {
    queue.enqueue(documentationUnit, "c1");
    queue.claim(10);
    advanceClock(Duration.ofHours(1));

    List<PdfWork> reclaimed = queue.claim(10);

    assertThat(reclaimed).hasSize(1);
    assertThat(reclaimed.getFirst().getAttemptCount()).isEqualTo(2);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenMarkFailedGivenRetryLeftThenJobWaitsForBackoffAndIsNotOpenWork() {
    queue.enqueue(documentationUnit, "c1");
    UUID id = queue.claim(10).getFirst().getId();

    queue.markFailed(id, new IllegalStateException("boom"));

    assertThat(count(PdfWorkStatus.PENDING)).isEqualTo(1);
    assertThat(queue.claim(10)).isEmpty();
    assertThat(queue.hasOpenWork(bucket)).isFalse();
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenMarkFailedGivenAllRetriesUsedThenFailedAndLaterRequestCreatesNewJob() {
    queue.enqueue(documentationUnit, "c1");
    for (int attempt = 1; attempt <= 4; attempt++) {
      UUID id = queue.claim(10).getFirst().getId();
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
  void testWhenEnqueueGivenNewChangelogArrivesAfterTwoFailuresThenRetriesAreReset() {
    queue.enqueue(documentationUnit, "c1");
    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claim(10).getFirst().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      advanceClock(Duration.ofMinutes(16));
    }

    queue.enqueue(documentationUnit, "c2");

    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claim(10).getFirst().getId();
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
  void testWhenMarkDoneGivenUploadedJobsThenTheyAreNoLongerListed() {
    queue.enqueue(documentationUnit, "c1");
    UUID id = queue.claim(10).getFirst().getId();
    queue.markUploaded(id);

    assertThat(queue.findUploaded(bucket)).hasSize(1);

    queue.markDone(List.of(id));

    assertThat(queue.findUploaded(bucket)).isEmpty();
    assertThat(count(PdfWorkStatus.DONE)).isEqualTo(1);
  }
}
