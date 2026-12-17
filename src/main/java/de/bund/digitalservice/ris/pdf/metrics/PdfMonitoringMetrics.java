package de.bund.digitalservice.ris.pdf.metrics;

import de.bund.digitalservice.ris.pdf.work.PdfWorkRepository;
import de.bund.digitalservice.ris.pdf.work.PdfWorkStatus;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** Exposes current PDF worker activities and durable queue sizes as metrics. */
@Component
public class PdfMonitoringMetrics {

  private static final PdfWorkStatus[] QUEUE_STATUSES = {
    PdfWorkStatus.PENDING, PdfWorkStatus.PROCESSING, PdfWorkStatus.PDF_UPLOADED
  };

  private final Map<Thread, WorkerState> workerStates = new HashMap<>();
  private final Map<WorkerState, AtomicInteger> workerCounts = new EnumMap<>(WorkerState.class);

  /**
   * Registers worker and queue gauges.
   *
   * @param meterRegistry metrics registry
   * @param repository PDF work persistence
   */
  public PdfMonitoringMetrics(MeterRegistry meterRegistry, PdfWorkRepository repository) {
    for (WorkerState state : WorkerState.values()) {
      AtomicInteger count = new AtomicInteger();
      workerCounts.put(state, count);
      Gauge.builder("ris.pdf.workers", count, AtomicInteger::get)
          .tag("state", state.name().toLowerCase(Locale.ROOT))
          .register(meterRegistry);
    }

    for (PdfWorkStatus status : QUEUE_STATUSES) {
      Gauge.builder("ris.pdf.queue.entries", repository, repo -> repo.countByStatus(status))
          .tag("status", status.name().toLowerCase(Locale.ROOT))
          .register(meterRegistry);
    }
  }

  /**
   * Sets the activity currently performed by the calling worker thread.
   *
   * @param state current worker activity
   */
  public synchronized void setWorkerState(WorkerState state) {
    Thread worker = Thread.currentThread();
    WorkerState previous = workerStates.get(worker);
    if (previous == null || previous == state) {
      return;
    }
    workerStates.put(worker, state);
    workerCounts.get(previous).decrementAndGet();
    workerCounts.get(state).incrementAndGet();
  }

  /** Registers the calling thread as an idle worker. */
  public synchronized void workerStarted() {
    Thread worker = Thread.currentThread();
    if (workerStates.putIfAbsent(worker, WorkerState.WAITING_FOR_WORK) == null) {
      workerCounts.get(WorkerState.WAITING_FOR_WORK).incrementAndGet();
    }
  }

  /** Removes the calling thread from the worker activity counts. */
  public synchronized void workerStopped() {
    WorkerState previous = workerStates.remove(Thread.currentThread());
    if (previous != null) {
      workerCounts.get(previous).decrementAndGet();
    }
  }

  /** Current high-level worker activity. */
  public enum WorkerState {
    WAITING_FOR_WORK,
    CLAIMING_WORK,
    PROCESSING,
    READING_SOURCE,
    WAITING_FOR_API_RATE_LIMIT,
    WAITING_FOR_API_RESPONSE,
    UPLOADING_PDF,
    PUBLISHING_CHANGELOG
  }
}
