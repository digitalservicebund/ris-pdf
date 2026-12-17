package de.bund.digitalservice.ris.pdf.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics.WorkerState;
import de.bund.digitalservice.ris.pdf.work.PdfWorkRepository;
import de.bund.digitalservice.ris.pdf.work.PdfWorkStatus;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class PdfMonitoringMetricsTest {

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private final PdfWorkRepository repository = mock(PdfWorkRepository.class);
  private final PdfMonitoringMetrics metrics = new PdfMonitoringMetrics(meterRegistry, repository);

  @AfterEach
  void tearDown() {
    meterRegistry.close();
  }

  @Test
  @Issue("RISDEV-13410")
  void testSetWorkerState_workerChanges_stateCountsTrackAndClearWorkerActivity() {
    metrics.workerStarted();
    metrics.setWorkerState(WorkerState.WAITING_FOR_API_RESPONSE);

    assertThat(workerCount("waiting_for_api_response")).isEqualTo(1);
    assertThat(workerCount("processing")).isZero();

    metrics.setWorkerState(WorkerState.PROCESSING);

    assertThat(workerCount("waiting_for_api_response")).isZero();
    assertThat(workerCount("processing")).isEqualTo(1);

    metrics.workerStopped();

    assertThat(workerCount("processing")).isZero();
  }

  @Test
  @Issue("RISDEV-13410")
  void testQueueGauge_pendingEntries_countIsExposed() {
    when(repository.countByStatus(PdfWorkStatus.PENDING)).thenReturn(42L);

    assertThat(meterRegistry.get("ris.pdf.queue.entries").tag("status", "pending").gauge().value())
        .isEqualTo(42.0);
  }

  private double workerCount(String state) {
    return meterRegistry.get("ris.pdf.workers").tag("state", state).gauge().value();
  }
}
