package de.bund.digitalservice.ris.pdf.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics.WorkerState;
import de.bund.digitalservice.ris.pdf.util.TestFixtures;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class PdfWorkerPoolTest {

  @Mock private PdfWorkQueue queue;
  @Mock private PdfJobProcessor processor;
  @Mock private PdfWork work;
  @Mock private PdfMonitoringMetrics metrics;

  @Nested
  class ProcessNext {

    @Test
    @Issue("RISDEV-13410")
    void testProcessNext_dueJob_itIsProcessed() {
      when(queue.claimNext()).thenReturn(Optional.of(work));
      var pool = new PdfWorkerPool(queue, processor, TestFixtures.properties(), metrics);

      assertThat(pool.processNext()).isTrue();

      verify(processor).process(work);
      verify(metrics).setWorkerState(WorkerState.CLAIMING_WORK);
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcessNext_noDueJob_nothingIsProcessed() {
      when(queue.claimNext()).thenReturn(Optional.empty());
      var pool = new PdfWorkerPool(queue, processor, TestFixtures.properties(), metrics);

      assertThat(pool.processNext()).isFalse();

      verify(processor, never()).process(any());
      verify(metrics).setWorkerState(WorkerState.CLAIMING_WORK);
    }
  }
}
