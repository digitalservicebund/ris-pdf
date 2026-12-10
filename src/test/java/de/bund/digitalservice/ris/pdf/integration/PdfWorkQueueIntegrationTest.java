package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.document.DocumentCandidate;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Epic("RISDEV-9854")
class PdfWorkQueueIntegrationTest extends BaseIntegrationTest {

  private static final String SOURCE = "V1/A/A.xml";

  @Autowired private PdfWorkQueue queue;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, BUCKET, "V1/");
  private final DocumentCandidate candidate = new DocumentCandidate(bucket, SOURCE);

  private long count(String status) {
    return jdbcTemplate.queryForObject(
        "SELECT count(*) FROM pdf_document_work WHERE status = ?", Long.class, status);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenEnqueueGivenSameDocumentTwiceThenOnePendingJob() {
    queue.enqueue(candidate, "c1");
    queue.enqueue(candidate, "c2");

    assertThat(count("PENDING")).isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT last_input_event_key FROM pdf_document_work", String.class))
        .isEqualTo("c2");
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenEnqueueGivenSameChangelogAgainThenNoNewJob() {
    queue.enqueue(candidate, "c1");
    queue.claim(10);
    queue.enqueue(candidate, "c1");

    assertThat(count("PENDING")).isZero();
    assertThat(count("PROCESSING")).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenEnqueueGivenDocumentInProcessingThenNewPendingJobWaitsForIt() {
    queue.enqueue(candidate, "c1");
    List<PdfWork> claimed = queue.claim(10);
    queue.enqueue(candidate, "c2");

    assertThat(claimed).hasSize(1);
    assertThat(count("PENDING")).isEqualTo(1);
    assertThat(queue.claim(10)).isEmpty();

    queue.markUploaded(claimed.getFirst().getId());

    assertThat(queue.claim(10)).hasSize(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenClaimGivenExpiredLeaseThenJobIsClaimedAgain() {
    queue.enqueue(candidate, "c1");
    queue.claim(10);
    jdbcTemplate.update("UPDATE pdf_document_work SET lease_until = now() - interval '1 minute'");

    List<PdfWork> reclaimed = queue.claim(10);

    assertThat(reclaimed).hasSize(1);
    assertThat(reclaimed.getFirst().getAttemptCount()).isEqualTo(2);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenMarkFailedGivenRetryLeftThenJobWaitsForBackoffAndIsNotOpenWork() {
    queue.enqueue(candidate, "c1");
    UUID id = queue.claim(10).getFirst().getId();

    queue.markFailed(id, new IllegalStateException("boom"));

    assertThat(count("PENDING")).isEqualTo(1);
    assertThat(queue.claim(10)).isEmpty();
    assertThat(queue.hasOpenWork(bucket)).isFalse();
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenMarkFailedGivenAllRetriesUsedThenFailedAndLaterRequestCreatesNewJob() {
    queue.enqueue(candidate, "c1");
    for (int attempt = 1; attempt <= 4; attempt++) {
      UUID id = queue.claim(10).getFirst().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      jdbcTemplate.update(
          "UPDATE pdf_document_work SET next_attempt_at = now() - interval '1 second'");
    }

    assertThat(count("FAILED")).isEqualTo(1);

    queue.enqueue(candidate, "c2");

    assertThat(count("FAILED")).isEqualTo(1);
    assertThat(count("PENDING")).isEqualTo(1);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenNewChangelogArrivesAfterTwoFailuresThenRetriesAreReset() {
    queue.enqueue(candidate, "c1");
    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claim(10).getFirst().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      jdbcTemplate.update(
          "UPDATE pdf_document_work SET next_attempt_at = now() - interval '1 second'");
    }

    queue.enqueue(candidate, "c2");

    for (int attempt = 0; attempt < 2; attempt++) {
      UUID id = queue.claim(10).getFirst().getId();
      queue.markFailed(id, new IllegalStateException("boom"));
      jdbcTemplate.update(
          "UPDATE pdf_document_work SET next_attempt_at = now() - interval '1 second'");
    }

    assertThat(count("PENDING")).isEqualTo(1);
    assertThat(count("FAILED")).isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT attempt_count FROM pdf_document_work WHERE status = 'PENDING'",
                Integer.class))
        .isEqualTo(2);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenMarkDoneGivenUploadedJobsThenTheyAreNoLongerListed() {
    queue.enqueue(candidate, "c1");
    UUID id = queue.claim(10).getFirst().getId();
    queue.markUploaded(id);

    assertThat(queue.findUploaded(bucket)).hasSize(1);

    queue.markDone(List.of(id));

    assertThat(queue.findUploaded(bucket)).isEmpty();
    assertThat(count("DONE")).isEqualTo(1);
  }
}
