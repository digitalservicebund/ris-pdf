package de.bund.digitalservice.ris.pdf.worker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketConfig;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics;
import de.bund.digitalservice.ris.pdf.publish.PdfChangelogPublisher;
import de.bund.digitalservice.ris.pdf.render.HtmlFingerprintService;
import de.bund.digitalservice.ris.pdf.render.HtmlRenderer;
import de.bund.digitalservice.ris.pdf.render.HtmlRendererRegistry;
import de.bund.digitalservice.ris.pdf.render.WeasyPrintClient;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.exception.SdkClientException;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class PdfJobProcessorTest {

  private static final byte[] PDF = {1, 2, 3};

  @Mock private BucketRegistry registry;
  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;
  @Mock private HtmlRendererRegistry rendererRegistry;
  @Mock private HtmlRenderer renderer;
  @Mock private HtmlFingerprintService fingerprintService;
  @Mock private PdfMonitoringMetrics metrics;
  @Mock private WeasyPrintClient weasyPrintClient;
  @Mock private PdfWorkQueue queue;
  @Mock private PdfChangelogPublisher publisher;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private PdfWork work;
  private PdfJobProcessor processor;

  @BeforeEach
  void setUp() {
    work = PdfWork.pending(bucket, "V1/A/A.xml", "c1", Instant.now());
    ReflectionTestUtils.setField(work, "id", UUID.randomUUID());
    processor =
        new PdfJobProcessor(
            registry,
            storageFactory,
            rendererRegistry,
            fingerprintService,
            metrics,
            weasyPrintClient,
            queue,
            publisher);
    when(registry.get("bucket", "V1/")).thenReturn(bucket);
    when(storageFactory.forBucket(bucket)).thenReturn(storage);
  }

  private void givenRenderingWorks() {
    givenHtmlRendered();
    when(weasyPrintClient.toPdfA2a("<html/>")).thenReturn(PDF);
  }

  private void givenHtmlRendered() {
    when(storage.open("V1/A/A.xml")).thenReturn(new ByteArrayInputStream(new byte[0]));
    when(rendererRegistry.forType(DocumentType.CASELAW)).thenReturn(renderer);
    when(renderer.toHtml(any(), anyString(), any())).thenReturn("<html/>");
    when(registry.configOf(bucket))
        .thenReturn(
            new BucketConfig(
                DocumentType.CASELAW,
                "bucket",
                "V1/",
                "http://localhost",
                "key",
                "secret",
                "eu-de",
                List.of()));
    when(fingerprintService.fingerprint("<html/>", List.of())).thenReturn("hash");
  }

  @Nested
  class Process {

    @Test
    @Issue("RISDEV-13410")
    void testProcess_existingSource_uploadsPdfAndMarksUploaded() {
      givenRenderingWorks();
      when(storage.exists("V1/A/A.xml")).thenReturn(true);
      when(storage.exists("V1/A/A.pdf")).thenReturn(false);

      processor.process(work);

      var order = inOrder(storage, queue, publisher);
      order.verify(storage).putPdf("V1/A/A.pdf", PDF);
      order.verify(queue).markUploaded(work.getId(), "hash");
      order.verify(publisher).flushIfIdle(bucket);
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcess_sourceDeletedMeanwhile_noUploadAndSourceMissing() {
      givenRenderingWorks();
      when(storage.exists("V1/A/A.xml")).thenReturn(false);
      when(storage.exists("V1/A/A.pdf")).thenReturn(false);

      processor.process(work);

      verify(storage, never()).putPdf(anyString(), any());
      verify(queue).markSourceMissing(work.getId());
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcess_existingPdfAndMatchingFingerprint_skipsPdfGeneration() {
      givenHtmlRendered();
      when(storage.exists("V1/A/A.pdf")).thenReturn(true);
      when(queue.latestHtmlFingerprint(bucket, "V1/A/A.xml")).thenReturn(Optional.of("hash"));

      processor.process(work);

      verify(queue).markSkippedUnchanged(work.getId(), "hash");
      verify(weasyPrintClient, never()).toPdfA2a(anyString());
      verify(storage, never()).putPdf(anyString(), any());
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcess_existingPdfWithoutFingerprint_rendersAndUploadsPdf() {
      givenHtmlRendered();
      when(weasyPrintClient.toPdfA2a("<html/>")).thenReturn(PDF);
      when(storage.exists("V1/A/A.xml")).thenReturn(true);
      when(storage.exists("V1/A/A.pdf")).thenReturn(true);
      when(queue.latestHtmlFingerprint(bucket, "V1/A/A.xml")).thenReturn(Optional.empty());

      processor.process(work);

      verify(weasyPrintClient).toPdfA2a("<html/>");
      verify(storage).putPdf("V1/A/A.pdf", PDF);
      verify(queue).markUploaded(work.getId(), "hash");
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcess_existingPdfWithDifferentFingerprint_rendersAndUploadsPdf() {
      givenRenderingWorks();
      when(storage.exists("V1/A/A.xml")).thenReturn(true, true);
      when(storage.exists("V1/A/A.pdf")).thenReturn(true);
      when(queue.latestHtmlFingerprint(bucket, "V1/A/A.xml"))
          .thenReturn(Optional.of("previous-hash"));

      processor.process(work);

      verify(weasyPrintClient).toPdfA2a("<html/>");
      verify(storage).putPdf("V1/A/A.pdf", PDF);
      verify(queue).markUploaded(work.getId(), "hash");
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcess_renderFailure_jobIsMarkedFailed() {
      when(storage.open("V1/A/A.xml")).thenReturn(new ByteArrayInputStream(new byte[0]));
      when(rendererRegistry.forType(DocumentType.CASELAW)).thenReturn(renderer);
      when(renderer.toHtml(any(), anyString(), any())).thenThrow(new RisException("broken xml"));

      processor.process(work);

      verify(queue).markFailed(any(UUID.class), any(RisException.class));
      verify(storage, never()).putPdf(anyString(), any());
      verify(publisher).flushIfIdle(bucket);
    }

    @Test
    @Issue("RISDEV-13410")
    void testProcess_publisherFailure_noExceptionIsThrown() {
      givenRenderingWorks();
      when(storage.exists("V1/A/A.xml")).thenReturn(true);
      when(storage.exists("V1/A/A.pdf")).thenReturn(false);
      doThrow(SdkClientException.create("S3 connection failed"))
          .when(publisher)
          .flushIfIdle(bucket);

      processor.process(work);

      verify(queue).markUploaded(work.getId(), "hash");
    }
  }
}
