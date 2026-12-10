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
  void testWhenResolveGivenDocumentationUnitXmlThenUnitWithPdfKey() {
    var documentationUnit = resolver.resolve(caselaw, "V1/KORE1/KORE1.xml").orElseThrow();

    assertThat(documentationUnit.sourceXmlKey()).isEqualTo("V1/KORE1/KORE1.xml");
    assertThat(documentationUnit.pdfKey()).isEqualTo("V1/KORE1/KORE1.pdf");
  }

  @ParameterizedTest
  @Issue("RISDEV-13410")
  @ValueSource(
      strings = {
        "V1/KORE1/other.xml",
        "V1/KORE1/KORE1.png",
        "V1/KORE1/attachment/KORE1.xml",
        "V1/KORE1/KORE1.pdf",
        "V1/KORE1/regelungstext-1.xml",
        "V1/KORE1.xml",
        "KORE1/KORE1.xml",
        "V1/changelogs/2026-10-20T04:40:59Z.json"
      })
  void testWhenResolveGivenNonDocumentationUnitKeyThenEmpty(String key) {
    assertThat(resolver.resolve(caselaw, key)).isEmpty();
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenResolveGivenNormsThenOnlyRegelungstextCounts() {
    assertThat(resolver.resolve(norms, "V1/eli/bund/bgbl-1/2020/s1/regelungstext-1.xml"))
        .isPresent();
    assertThat(resolver.resolve(norms, "V1/eli/bund/bgbl-1/2020/s1/s1.xml")).isEmpty();
    assertThat(resolver.resolve(norms, "V1/eli/bund/bgbl-1/2020/s1/regelungstext-2.xml")).isEmpty();
  }
}
