package de.bund.digitalservice.ris.pdf.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class BucketRegistryTest {

  private static PdfProperties properties(List<BucketConfig> buckets) {
    return new PdfProperties(
        buckets,
        20,
        new PdfProperties.WeasyPrint(
            "http://weasyprint", "weasy-user", "weasy-password", 5, Duration.ofSeconds(300)),
        3,
        Duration.ofMinutes(15),
        Duration.ofMinutes(30));
  }

  @Test
  @Issue("RISDEV-13410")
  void testActiveBuckets_configuredTypes_onlyThoseAreReturned() {
    var config =
        new BucketConfig(
            DocumentType.CASELAW,
            "ds-ris-cl-ldml-prod",
            "",
            "http://localhost:9000",
            "key",
            "secret",
            "eu-de",
            List.of());
    var registry = new BucketRegistry(properties(List.of(config)));

    assertThat(registry.activeBuckets())
        .containsExactly(new Bucket(DocumentType.CASELAW, "ds-ris-cl-ldml-prod", ""));
    assertThat(registry.activeBuckets().getFirst().changelogPrefix()).isEqualTo("changelogs/");
  }

  @Test
  @Issue("RISDEV-13410")
  void testConfigOf_bucket_credentialsAreReturnedButNotInToString() {
    var config =
        new BucketConfig(
            DocumentType.NORMS,
            "bucket",
            "V2/",
            "http://localhost:9000",
            "123456789",
            "abcdefghij",
            "eu-de",
            List.of("//head/meta[@name='dcterms.created']"));
    var registry = new BucketRegistry(properties(List.of(config)));
    var bucket = registry.get("bucket", "V2/");

    assertThat(registry.configOf(bucket).secretAccessKey()).isEqualTo("abcdefghij");
    assertThat(registry.configOf(bucket).htmlFingerprintIgnoreXpaths())
        .containsExactly("//head/meta[@name='dcterms.created']");
    assertThat(config.toString()).doesNotContain("abcdefghij").doesNotContain("123456789");
    assertThat(bucket.changelogPrefix()).isEqualTo("V2/changelogs/");
  }

  @Test
  @Issue("RISDEV-13410")
  void testBucketConfig_prefixWithoutSlash_prefixIsNotNormalized() {
    var config =
        new BucketConfig(
            DocumentType.CASELAW,
            "bucket",
            "V2",
            "http://localhost:9000",
            "key",
            "secret",
            "eu-de",
            List.of());

    assertThat(config.prefix()).isEqualTo("V2");
  }
}
