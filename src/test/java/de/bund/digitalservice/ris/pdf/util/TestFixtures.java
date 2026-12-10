package de.bund.digitalservice.ris.pdf.util;

import de.bund.digitalservice.ris.pdf.config.BucketConfig;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import java.time.Duration;
import java.util.Map;

/** Shared builders for unit tests. */
public final class TestFixtures {

  private TestFixtures() {}

  public static PdfProperties properties() {
    return properties(
        Map.of(
            DocumentType.CASELAW,
            new BucketConfig(
                "ds-ris-cl-ldml-test", "", "http://localhost:9000", "key", "secret", "eu-de")));
  }

  public static PdfProperties properties(Map<DocumentType, BucketConfig> buckets) {
    return new PdfProperties(
        buckets,
        Duration.ofSeconds(30),
        20,
        new PdfProperties.WeasyPrint(
            "http://weasyprint", "weasy-user", "weasy-password", 5, Duration.ofSeconds(300)),
        3,
        Duration.ofMinutes(15),
        Duration.ofMinutes(5),
        Duration.ofMinutes(30));
  }
}
