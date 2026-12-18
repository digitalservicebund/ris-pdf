package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.publish.PdfChangelogPublisher;
import de.bund.digitalservice.ris.pdf.render.HtmlRenderer;
import de.bund.digitalservice.ris.pdf.render.HtmlRendererRegistry;
import de.bund.digitalservice.ris.pdf.render.WeasyPrintClient;
import de.bund.digitalservice.ris.pdf.scan.ChangelogScanner;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import de.bund.digitalservice.ris.pdf.work.PdfWorkStatus;
import de.bund.digitalservice.ris.pdf.worker.PdfJobProcessor;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.S3Object;

@Epic("RISDEV-9854")
class PdfPipelineIntegrationTest extends BaseIntegrationTest {

  private static final byte[] PDF = "%PDF-fake".getBytes(StandardCharsets.UTF_8);

  @MockitoBean private HtmlRendererRegistry rendererRegistry;
  @MockitoBean private WeasyPrintClient weasyPrintClient;

  @Autowired private ChangelogScanner scanner;
  @Autowired private PdfWorkQueue queue;
  @Autowired private PdfJobProcessor processor;
  @Autowired private PdfChangelogPublisher publisher;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, BUCKET, "V1/");

  @BeforeEach
  void stubRendering() {
    HtmlRenderer renderer = mock(HtmlRenderer.class);
    when(renderer.toHtml(any(), anyString(), any())).thenReturn("<html/>");
    when(rendererRegistry.forType(DocumentType.CASELAW)).thenReturn(renderer);
    when(weasyPrintClient.toPdfA2a("<html/>")).thenReturn(PDF);
  }

  private void processAllDue() {
    while (true) {
      var next = queue.claimNext();
      if (next.isEmpty()) {
        return;
      }
      processor.process(next.get());
    }
  }

  private List<String> keysWithSuffix(String suffix) {
    return S3_CLIENT
        .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(BUCKET).build())
        .contents()
        .stream()
        .map(S3Object::key)
        .filter(key -> key.endsWith(suffix))
        .toList();
  }

  @Test
  @Issue("RISDEV-13410")
  void testPipelineRuns_changelog_pdfIsUploadedAndPdfChangelogPublished() {
    putObject("V1/A/A.xml", "<a/>");
    putObject("V1/B/B.xml", "<b/>");
    putObject("V1/changelogs/2026-10-20T04:00:00Z.json", "{\"changed\":[\"A/A.xml\",\"B/B.xml\"]}");

    scanner.scan(bucket);
    processAllDue();
    publisher.flush(bucket);

    assertThat(keysWithSuffix(".pdf")).containsExactly("V1/A/A.pdf", "V1/B/B.pdf");
    assertThat(keysWithSuffix("-pdf.json")).hasSize(1);
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsOnly(PdfWorkStatus.DONE);
  }

  @Test
  @Issue("RISDEV-13410")
  void testPipelineRuns_sourceDeletedDuringRendering_noPdfIsUploaded() {
    putObject("V1/A/A.xml", "<a/>");
    putObject("V1/changelogs/2026-10-20T04:00:00Z.json", "{\"changed\":[\"A/A.xml\"]}");
    when(weasyPrintClient.toPdfA2a("<html/>"))
        .thenAnswer(invocation -> {
          S3_CLIENT.deleteObject(b -> b.bucket(BUCKET).key("V1/A/A.xml"));
          return PDF;
        });

    scanner.scan(bucket);
    processAllDue();

    assertThat(keysWithSuffix(".pdf")).isEmpty();
    assertThat(keysWithSuffix("-pdf.json")).isEmpty();
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsExactly(PdfWorkStatus.SOURCE_MISSING);
  }

  @Test
  @Issue("RISDEV-13410")
  void testPipelineRuns_existingPdfWithoutFingerprint_isRenderedThenUnchangedHtmlIsSkipped() {
    putObject("V1/A/A.xml", "<a/>");
    putObject("V1/A/A.pdf", "%PDF-fake");
    putObject("V1/changelogs/2026-10-20T04:00:00Z.json", "{\"changed\":[\"A/A.xml\"]}");

    scanner.scan(bucket);
    processAllDue();
    publisher.flush(bucket);

    assertThat(keysWithSuffix(".pdf")).containsExactly("V1/A/A.pdf");
    assertThat(keysWithSuffix("-pdf.json")).hasSize(1);
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsExactly(PdfWorkStatus.DONE);

    putObject("V1/changelogs/2026-10-21T04:00:00Z.json", "{\"changed\":[\"A/A.xml\"]}");
    scanner.scan(bucket);
    processAllDue();

    assertThat(keysWithSuffix("-pdf.json")).hasSize(1);
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsExactly(PdfWorkStatus.DONE, PdfWorkStatus.SKIPPED_UNCHANGED);
    verify(weasyPrintClient).toPdfA2a(anyString());
  }
}
