package de.bund.digitalservice.ris.pdf.worker;

import de.bund.digitalservice.ris.pdf.common.api.LoggingKeys;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketConfig;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics.WorkerState;
import de.bund.digitalservice.ris.pdf.publish.PdfChangelogPublisher;
import de.bund.digitalservice.ris.pdf.render.HtmlFingerprintService;
import de.bund.digitalservice.ris.pdf.render.HtmlRendererRegistry;
import de.bund.digitalservice.ris.pdf.render.WeasyPrintClient;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Creates the PDF of one claimed job and reports the outcome to the queue. */
@Component
@CustomLog
@RequiredArgsConstructor
public class PdfJobProcessor {

  private final BucketRegistry registry;
  private final PublicationStorageFactory storageFactory;
  private final HtmlRendererRegistry rendererRegistry;
  private final HtmlFingerprintService fingerprintService;
  private final PdfMonitoringMetrics metrics;
  private final WeasyPrintClient weasyPrintClient;
  private final PdfWorkQueue queue;
  private final PdfChangelogPublisher publisher;

  /**
   * Renders and uploads the PDF. Failures are recorded in the queue and never thrown. The source
   * XML is checked again after rendering; if it was deleted meanwhile, nothing is uploaded and the
   * job ends as source missing without retry.
   *
   * @param work claimed job
   */
  public void process(PdfWork work) {
    Bucket bucket = null;
    try {
      metrics.setWorkerState(WorkerState.READING_SOURCE);
      bucket = registry.get(work.getBucketName(), work.getPrefix());
      PublicationStorage storage = storageFactory.forBucket(bucket);
      String html;
      try (InputStream xml = storage.open(work.getSourceXmlKey())) {
        html =
            rendererRegistry
                .forType(bucket.documentType())
                .toHtml(bucket, work.getSourceXmlKey(), xml);
      }

      metrics.setWorkerState(WorkerState.PROCESSING);
      BucketConfig bucketConfig = registry.configOf(bucket);
      String htmlFingerprint =
          fingerprintService.fingerprint(html, bucketConfig.htmlFingerprintIgnoreXpaths());

      if (shouldRenderPdf(bucket, storage, work, htmlFingerprint)) {
        byte[] pdf = weasyPrintClient.toPdfA2a(html);
        // we need to check again in case the document is removed during the rendering
        if (storage.exists(work.getSourceXmlKey())) {
          metrics.setWorkerState(WorkerState.UPLOADING_PDF);
          storage.putPdf(work.pdfKey(), pdf);
          metrics.setWorkerState(WorkerState.PROCESSING);
          queue.markUploaded(work.getId(), htmlFingerprint);
          log.atInfo("worker.pdf-job-processor.pdf-uploaded")
              .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
              .addMdcArgument(LoggingKeys.PDF_KEY, work.pdfKey())
              .addMdcArgument(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
              .addMdcArgument(LoggingKeys.WORK_ID, work.getId())
              .addMdcArgument(LoggingKeys.ATTEMPT_COUNT, work.getAttemptCount())
              .log("Uploaded PDF {} for document {} as work {} after attempt {}.");
        } else {
          queue.markSourceMissing(work.getId());
          log.atInfo("worker.pdf-job-processor.source-missing")
              .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
              .addMdcArgument(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
              .addMdcArgument(LoggingKeys.WORK_ID, work.getId())
              .log("Source document {} disappeared during rendering for work {}.");
        }
      }
    } catch (IOException | RuntimeException e) {
      log.atWarn("worker.pdf-job-processor.failed")
          .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
          .addKeyValue(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
          .addKeyValue(LoggingKeys.WORK_ID, work.getId())
          .addMdcArgument(LoggingKeys.ATTEMPT_COUNT, work.getAttemptCount())
          .setCauseArgument(e)
          .log("PDF creation failed in attempt {}: {}");
      queue.markFailed(work.getId(), e);
    }
    flushIfIdle(bucket);
  }

  private boolean shouldRenderPdf(
      Bucket bucket, PublicationStorage storage, PdfWork work, String htmlFingerprint) {
    if (!storage.exists(work.pdfKey())) {
      return true;
    }

    Optional<String> previousFingerprint =
        queue.latestHtmlFingerprint(bucket, work.getSourceXmlKey());
    if (previousFingerprint.filter(htmlFingerprint::equals).isEmpty()) {
      return true;
    }

    queue.markSkippedUnchanged(work.getId(), htmlFingerprint);
    log.atInfo("worker.pdf-job-processor.pdf-skipped-unchanged")
        .addKeyValue(LoggingKeys.BUCKET_NAME, work.getBucketName())
        .addMdcArgument(LoggingKeys.PDF_KEY, work.pdfKey())
        .addMdcArgument(LoggingKeys.SOURCE_KEY, work.getSourceXmlKey())
        .addMdcArgument(LoggingKeys.WORK_ID, work.getId())
        .log("Skipped PDF creation because the existing PDF matches the rendered content.");
    return false;
  }

  private void flushIfIdle(Bucket bucket) {
    if (bucket == null) {
      return;
    }
    metrics.setWorkerState(WorkerState.PUBLISHING_CHANGELOG);
    try {
      publisher.flushIfIdle(bucket);
    } catch (RuntimeException e) {
      log.atError("worker.pdf-job-processor.flush-failed")
          .addKeyValue(LoggingKeys.BUCKET_NAME, bucket.name())
          .setCauseArgument(e)
          .log("Publishing the PDF changelog failed, retrying with the next scheduled flush: {}");
    } finally {
      metrics.setWorkerState(WorkerState.PROCESSING);
    }
  }
}
