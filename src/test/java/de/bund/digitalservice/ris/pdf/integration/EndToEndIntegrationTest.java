package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.publish.PdfChangelogPublisher;
import de.bund.digitalservice.ris.pdf.scan.ChangelogScanner;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import de.bund.digitalservice.ris.pdf.work.PdfWorkStatus;
import de.bund.digitalservice.ris.pdf.worker.PdfJobProcessor;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * Runs the whole service on one example: real PostgreSQL, S3Mock, the real case law transformation
 * and a fake WeasyPrint HTTP service.
 */
@Epic("RISDEV-9854")
class EndToEndIntegrationTest extends BaseIntegrationTest {

  private static final String FOLDER = "V1/KORE000000001/";
  private static final String XML_KEY = FOLDER + "KORE000000001.xml";
  private static final String PDF_KEY = FOLDER + "KORE000000001.pdf";

  @Autowired private ChangelogScanner scanner;
  @Autowired private PdfWorkQueue queue;
  @Autowired private PdfJobProcessor processor;
  @Autowired private PdfChangelogPublisher publisher;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, BUCKET, "V1/");

  private void runWorkers() {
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

  private String read(String key) throws IOException {
    try (InputStream in = S3_CLIENT.getObject(b -> b.bucket(BUCKET).key(key))) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @Issue("RISDEV-13410")
  void testServiceRuns_publishedCaselaw_pdfAndPdfChangelogAreWritten() throws IOException {
    S3_CLIENT.putObject(
        b -> b.bucket(BUCKET).key(XML_KEY),
        RequestBody.fromBytes(
            new ClassPathResource("fixtures/caselaw-example.xml").getContentAsByteArray()));
    S3_CLIENT.putObject(
        b -> b.bucket(BUCKET).key(FOLDER + "bild.png").contentType("image/png"),
        RequestBody.fromBytes(new byte[] {1, 2}));
    putObject(
        "V1/changelogs/2026-10-20T04:00:00Z.json",
        "{\"changed\":[\"KORE000000001/KORE000000001.xml\",\"KORE000000001/bild.png\"]}");

    scanner.scan(bucket);
    runWorkers();
    publisher.flush(bucket);

    assertThat(WEASYPRINT_REQUESTS).hasSize(1);
    assertThat(WEASYPRINT_REQUESTS.getFirst())
        .contains("Beispieltext der Entscheidung.")
        .contains("data:image/png;base64,AQI=");
    assertThat(keysWithSuffix(".pdf")).containsExactly(PDF_KEY);
    assertThat(read(PDF_KEY)).isEqualTo(new String(FAKE_PDF, StandardCharsets.UTF_8));
    List<String> pdfChangelogs = keysWithSuffix("-pdf.json");
    assertThat(pdfChangelogs).hasSize(1);
    assertThat(read(pdfChangelogs.getFirst()))
        .isEqualTo("{\"changed\":[\"KORE000000001/KORE000000001.pdf\"]}");
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsExactly(PdfWorkStatus.DONE);
  }

  @Test
  @Issue("RISDEV-13410")
  void testServiceRuns_laterUnchangedChange_pdfIsNotRenderedAndOwnChangelogIsIgnored()
      throws IOException {
    S3_CLIENT.putObject(
        b -> b.bucket(BUCKET).key(XML_KEY),
        RequestBody.fromBytes(
            new ClassPathResource("fixtures/caselaw-example.xml").getContentAsByteArray()));
    S3_CLIENT.putObject(
        b -> b.bucket(BUCKET).key(FOLDER + "bild.png").contentType("image/png"),
        RequestBody.fromBytes(new byte[] {1, 2}));
    putObject(
        "V1/changelogs/2026-10-20T04:00:00Z.json",
        "{\"changed\":[\"KORE000000001/KORE000000001.xml\"]}");
    scanner.scan(bucket);
    runWorkers();
    publisher.flush(bucket);

    putObject(
        "V1/changelogs/2026-10-20T05:00:00Z.json",
        "{\"changed\":[\"KORE000000001/KORE000000001.xml\"]}");
    scanner.scan(bucket);
    runWorkers();

    assertThat(WEASYPRINT_REQUESTS).hasSize(1);
    assertThat(keysWithSuffix("-pdf.json")).hasSize(1);
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsExactly(PdfWorkStatus.DONE, PdfWorkStatus.SKIPPED_UNCHANGED);
  }

  @Test
  @Issue("RISDEV-13410")
  void testServiceRuns_laterChangedContent_pdfIsRenderedAgainAndOwnChangelogIsIgnored()
      throws IOException {
    String originalXml =
        new String(
            new ClassPathResource("fixtures/caselaw-example.xml").getContentAsByteArray(),
            StandardCharsets.UTF_8);
    String changedXml =
        originalXml.replace("Beispieltext der Entscheidung.", "Geaenderter Text der Entscheidung.");
    assertThat(changedXml).isNotEqualTo(originalXml);

    putObject(XML_KEY, originalXml);
    S3_CLIENT.putObject(
        b -> b.bucket(BUCKET).key(FOLDER + "bild.png").contentType("image/png"),
        RequestBody.fromBytes(new byte[] {1, 2}));
    putObject(
        "V1/changelogs/2026-10-20T04:00:00Z.json",
        "{\"changed\":[\"KORE000000001/KORE000000001.xml\"]}");
    scanner.scan(bucket);
    runWorkers();
    publisher.flush(bucket);

    putObject(XML_KEY, changedXml);
    putObject(
        "V1/changelogs/2026-10-20T05:00:00Z.json",
        "{\"changed\":[\"KORE000000001/KORE000000001.xml\"]}");
    scanner.scan(bucket);
    runWorkers();
    publisher.flush(bucket);

    assertThat(WEASYPRINT_REQUESTS).hasSize(2);
    assertThat(WEASYPRINT_REQUESTS.getLast()).contains("Geaenderter Text der Entscheidung.");
    assertThat(keysWithSuffix("-pdf.json")).hasSize(2);
    assertThat(pdfWorkRepository.findAll())
        .extracting(PdfWork::getStatus)
        .containsExactly(PdfWorkStatus.DONE, PdfWorkStatus.DONE);
  }
}
