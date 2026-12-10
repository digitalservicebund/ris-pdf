package de.bund.digitalservice.ris.pdf.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class BucketRegistryTest {

  private static PdfProperties properties(Map<DocumentType, BucketConfig> buckets) {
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

  @Test
  @Issue("RISDEV-13410")
  void testWhenActiveBucketsGivenConfiguredTypesThenOnlyThoseAreReturned() {
    var config =
        new BucketConfig(
            "ds-ris-cl-ldml-prod", "", "http://localhost:9000", "key", "secret", "eu-de");
    var registry = new BucketRegistry(properties(Map.of(DocumentType.CASELAW, config)));

    assertThat(registry.activeBuckets())
        .containsExactly(new Bucket(DocumentType.CASELAW, "ds-ris-cl-ldml-prod", ""));
    assertThat(registry.activeBuckets().getFirst().changelogPrefix()).isEqualTo("changelogs/");
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenConfigOfGivenBucketThenCredentialsAreReturnedButNotInToString() {
    var config =
        new BucketConfig("bucket", "V2/", "http://localhost:9000", "key", "secret", "eu-de");
    var registry = new BucketRegistry(properties(Map.of(DocumentType.NORMS, config)));
    var bucket = registry.get("bucket", "V2/");

    assertThat(registry.configOf(bucket).secretAccessKey()).isEqualTo("secret");
    assertThat(config.toString()).doesNotContain("secret").doesNotContain("key");
    assertThat(bucket.changelogPrefix()).isEqualTo("V2/changelogs/");
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenBucketConfigGivenPrefixWithoutSlashThenPrefixIsNotNormalized() {
    var config =
        new BucketConfig("bucket", "V2", "http://localhost:9000", "key", "secret", "eu-de");

    assertThat(config.prefix()).isEqualTo("V2");
  }
}
