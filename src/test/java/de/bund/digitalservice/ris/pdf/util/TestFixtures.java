package de.bund.digitalservice.ris.pdf.util;

import de.bund.digitalservice.ris.pdf.config.BucketConfig;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.config.PdfProperties;
import java.time.Duration;
import java.util.List;

/** Shared builders for unit tests. */
public final class TestFixtures {

  private TestFixtures() {}

  public static PdfProperties properties() {
    return properties(
        List.of(
            new BucketConfig(
                DocumentType.CASELAW,
                "ds-ris-cl-ldml-test",
                "",
                "http://localhost:9000",
                "key",
                "secret",
                "eu-de",
                List.of())));
  }

  public static PdfProperties properties(List<BucketConfig> buckets) {
    return new PdfProperties(
        buckets,
        20,
        new PdfProperties.WeasyPrint(
            "http://weasyprint", "weasy-user", "weasy-password", 5, Duration.ofSeconds(300)),
        3,
        Duration.ofMinutes(15),
        Duration.ofMinutes(30));
  }
}
