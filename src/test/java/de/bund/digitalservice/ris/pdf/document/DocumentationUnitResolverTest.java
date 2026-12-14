package de.bund.digitalservice.ris.pdf.document;

import static org.assertj.core.api.Assertions.assertThat;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Epic("RISDEV-9854")
class DocumentationUnitResolverTest {

  private final DocumentationUnitResolver resolver = new DocumentationUnitResolver();
  private final Bucket caselaw = new Bucket(DocumentType.CASELAW, "cl", "V1/");
  private final Bucket norms = new Bucket(DocumentType.NORMS, "n", "V1/");

  @Test
  @Issue("RISDEV-13410")
  void testResolve_documentationUnitXml_unitWithPdfKey() {
    var documentationUnit = resolver.resolve(caselaw, "KORE1/KORE1.xml").orElseThrow();

    assertThat(documentationUnit.sourceXmlKey()).isEqualTo("V1/KORE1/KORE1.xml");
    assertThat(documentationUnit.pdfKey()).isEqualTo("V1/KORE1/KORE1.pdf");
  }

  @Test
  @Issue("RISDEV-13410")
  void testResolve_prefixRelativeDocumentationUnitXml_addsBucketPrefix() {
    var documentationUnit =
        resolver.resolve(caselaw, "WBRE202600436/WBRE202600436.xml").orElseThrow();

    assertThat(documentationUnit.sourceXmlKey()).isEqualTo("V1/WBRE202600436/WBRE202600436.xml");
  }

  @ParameterizedTest
  @Issue("RISDEV-13410")
  @ValueSource(
      strings = {
        "KORE1/other.xml",
        "KORE1/KORE1.png",
        "KORE1/attachment/KORE1.xml",
        "KORE1/KORE1.pdf",
        "KORE1/regelungstext-1.xml",
        "KORE1.xml",
        "changelogs/2026-10-20T04:40:59Z.json"
      })
  void testResolve_nonDocumentationUnitKey_empty(String key) {
    assertThat(resolver.resolve(caselaw, key)).isEmpty();
  }

  @Test
  @Issue("RISDEV-13410")
  void testResolve_norms_onlyRegelungstextCounts() {
    assertThat(resolver.resolve(norms, "eli/bund/bgbl-1/2020/s1/regelungstext-1.xml")).isPresent();
    assertThat(resolver.resolve(norms, "eli/bund/bgbl-1/2020/s1/s1.xml")).isEmpty();
    assertThat(resolver.resolve(norms, "eli/bund/bgbl-1/2020/s1/regelungstext-2.xml")).isEmpty();
  }
}
