package de.bund.digitalservice.ris.pdf.worker;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics.WorkerState;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import lombok.CustomLog;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/** Runs the configured number of workers that claim and process jobs until shutdown. */
@Component
@CustomLog
@ConditionalOnProperty(
    name = "ris.pdf.scheduling-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class PdfWorkerPool implements SmartLifecycle {

  private static final Duration IDLE_WAIT = Duration.ofSeconds(30);
  private static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(30);

  private final PdfWorkQueue queue;
  private final PdfJobProcessor processor;
  private final PdfMonitoringMetrics metrics;
  private final int workerCount;
  private volatile boolean running;
  private ExecutorService executor;

  /**
   * Creates the pool.
   *
   * @param queue job queue
   * @param processor processes a single job
   * @param properties service configuration
   * @param metrics worker activity metrics
   */
  public PdfWorkerPool(
      PdfWorkQueue queue,
      PdfJobProcessor processor,
      PdfProperties properties,
      PdfMonitoringMetrics metrics) {
    this.queue = queue;
    this.processor = processor;
    this.workerCount = properties.workerCount();
    this.metrics = metrics;
  }

  /**
   * Claims and processes one job.
   *
   * @return true if a job was processed, false if none was due
   */
  public boolean processNext() {
    metrics.setWorkerState(WorkerState.CLAIMING_WORK);
    Optional<PdfWork> claimed;
    try {
      claimed = queue.claimNext();
    } finally {
      metrics.setWorkerState(WorkerState.WAITING_FOR_WORK);
    }
    if (claimed.isEmpty()) {
      return false;
    }
    metrics.setWorkerState(WorkerState.PROCESSING);
    try {
      processor.process(claimed.get());
    } finally {
      metrics.setWorkerState(WorkerState.WAITING_FOR_WORK);
    }
    return true;
  }

  @Override
  public synchronized void start() {
    if (running) {
      return;
    }
    running = true;
    executor =
        Executors.newFixedThreadPool(
            workerCount, Thread.ofPlatform().name("pdf-worker-", 1).factory());
    for (int i = 0; i < workerCount; i++) {
      executor.execute(this::workLoop);
    }
    log.atInfo("worker.pdf-worker-pool.started")
        .addMdcArgument(LoggingKeys.NUMBER_OF_WORKERS, workerCount)
        .log("Started PDF worker pool with {} workers.");
  }

  @Override
  public synchronized void stop() {
    running = false;
    if (executor == null) {
      return;
    }
    executor.shutdown();
    try {
      if (!executor.awaitTermination(SHUTDOWN_WAIT.toSeconds(), TimeUnit.SECONDS)) {
        executor.shutdownNow();
      }
    } catch (InterruptedException _) {
      executor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  private void workLoop() {
    metrics.workerStarted();
    try {
      while (running && runWorkerIteration()) {
        // everything happens in the condition
      }
    } catch (OutOfMemoryError e) {
      log.atError("worker.pdf-worker-pool.out-of-memory")
          .addMdcArgument(LoggingKeys.NUMBER_OF_WORKERS, workerCount)
          .setCause(e)
          .log("PDF worker ran out of memory; restarting worker.");
      restartWorker();
    } finally {
      metrics.workerStopped();
    }
  }

  private boolean runWorkerIteration() {
    try {
      if (!processNext()) {
        Thread.sleep(IDLE_WAIT);
      }
      return true;
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
      return false;
    } catch (RuntimeException e) {
      log.atError("worker.pdf-worker-pool.loop-failed")
          .setCauseArgument(e)
          .log("Worker iteration failed: {}");
      sleepQuietly();
      return true;
    }
  }

  private void restartWorker() {
    ExecutorService currentExecutor = executor;
    if (!running || currentExecutor == null || currentExecutor.isShutdown()) {
      return;
    }
    try {
      currentExecutor.execute(this::workLoop);
    } catch (RejectedExecutionException e) {
      if (!currentExecutor.isShutdown()) {
        throw e;
      }
    }
  }

  private void sleepQuietly() {
    try {
      Thread.sleep(IDLE_WAIT);
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
    }
  }
}
