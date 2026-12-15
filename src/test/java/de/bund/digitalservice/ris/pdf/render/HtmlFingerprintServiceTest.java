package de.bund.digitalservice.ris.pdf.render;

import static org.assertj.core.api.Assertions.assertThat;

import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.List;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-13410")
class HtmlFingerprintServiceTest {

  private static final List<String> CASELAW_IGNORE_XPATHS =
      List.of(
          "//head/meta[@name='dcterms.created']",
          "//head/meta[@name='dcterms.modified']",
          "//dl[@class='metadata-pdf']/div[dt[normalize-space(.)='Stand PDF:']]");

  private final HtmlFingerprintService service = new HtmlFingerprintService();

  @Test
  @Issue("RISDEV-13410")
  void testFingerprint_whenCaselawDatesChange_thenFingerprintIsStable() {
    String first = caselawHtml("2025-01-01", "2025-01-02", "02.01.2025", "<p>Urteil</p>");
    String second = caselawHtml("2026-03-01", "2026-03-02", "02.03.2026", "<p>Urteil</p>");

    assertThat(service.fingerprint(first, CASELAW_IGNORE_XPATHS))
        .isEqualTo(service.fingerprint(second, CASELAW_IGNORE_XPATHS));
  }

  @Test
  @Issue("RISDEV-13410")
  void testFingerprint_whenCaselawContentChanges_thenFingerprintChanges() {
    String first = caselawHtml("2025-01-01", "2025-01-02", "02.01.2025", "<p>Urteil A</p>");
    String second = caselawHtml("2025-01-01", "2025-01-02", "02.01.2025", "<p>Urteil B</p>");

    assertThat(service.fingerprint(first, CASELAW_IGNORE_XPATHS))
        .isNotEqualTo(service.fingerprint(second, CASELAW_IGNORE_XPATHS));
  }

  @Test
  @Issue("RISDEV-13410")
  void testFingerprint_whenOtherDocumentDatesChange_thenMetadataIsIncluded() {
    String first = caselawHtml("2025-01-01", "2025-01-02", "02.01.2025", "<p>Urteil</p>");
    String second = caselawHtml("2026-03-01", "2026-03-02", "02.03.2026", "<p>Urteil</p>");

    assertThat(service.fingerprint(first, List.of()))
        .isNotEqualTo(service.fingerprint(second, List.of()));
  }

  private String caselawHtml(String created, String modified, String pdfDate, String content) {
    return """
    <html>
      <head>
        <meta name="dcterms.created" content="%s">
        <meta name="dcterms.modified" content="%s">
      </head>
      <body>
        <dl class="metadata-pdf">
          <div><dt>Stand PDF:</dt><dd>%s</dd></div>
          <div><dt>Aktenzeichen:</dt><dd>1 A 2/25</dd></div>
        </dl>
        %s
      </body>
    </html>
    """
        .formatted(created, modified, pdfDate, content);
  }
}
