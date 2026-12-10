package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Epic("RISDEV-9854")
class PublicationStorageIntegrationTest extends BaseIntegrationTest {

  @Autowired private PublicationStorageFactory storageFactory;

  private PublicationStorage storage;

  @BeforeEach
  void createStorage() {
    storage = storageFactory.forBucket(new Bucket(DocumentType.CASELAW, BUCKET, "V1/"));
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenListKeysGivenMoreThanOnePageThenAllKeysUnderPrefixAreReturned() {
    for (int i = 0; i < 1100; i++) {
      putObject("V1/doc%04d/doc%04d.xml".formatted(i, i), "x");
    }
    putObject("other/file.xml", "x");

    try (Stream<String> keys = storage.listKeys("V1/")) {
      assertThat(keys).hasSize(1100);
    }
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenListKeysGivenStartAfterThenEarlierKeysAreNotReturned() {
    putObject("V1/changelogs/2026-10-20T04:00:00Z.json", "{}");
    putObject("V1/changelogs/2026-10-20T05:00:00Z.json", "{}");
    putObject("V1/changelogs/2026-10-20T06:00:00Z.json", "{}");

    try (Stream<String> keys =
        storage.listKeys(
            "V1/changelogs/", Optional.of("V1/changelogs/2026-10-20T04:00:00Z.json"))) {
      assertThat(keys)
          .containsExactly(
              "V1/changelogs/2026-10-20T05:00:00Z.json", "V1/changelogs/2026-10-20T06:00:00Z.json");
    }
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenOpenGivenExistingObjectThenContentIsReturned() throws IOException {
    putObject("V1/A/A.xml", "<a/>");

    try (InputStream in = storage.open("V1/A/A.xml")) {
      assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("<a/>");
    }
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenGetGivenObjectThenS3ContentTypeIsReturned() throws IOException {
    String key = "V1/A/image.png";
    S3_CLIENT.putObject(
        PutObjectRequest.builder().bucket(BUCKET).key(key).contentType("image/png").build(),
        RequestBody.fromBytes(new byte[] {1, 2, 3}));

    try (var file = storage.get(key)) {
      assertThat(file.contentType()).isEqualTo("image/png");
      assertThat(file.content().readAllBytes()).containsExactly(1, 2, 3);
    }
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenOpenGivenMissingObjectThenThrowsRisException() {
    assertThatThrownBy(() -> storage.open("V1/missing.xml")).isInstanceOf(RisException.class);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenExistsGivenExistingAndMissingObjectThenReportsCorrectly() {
    putObject("V1/A/A.xml", "<a/>");

    assertThat(storage.exists("V1/A/A.xml")).isTrue();
    assertThat(storage.exists("V1/B/B.xml")).isFalse();
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenPutPdfGivenExistingPdfThenItIsOverwritten() throws IOException {
    storage.putPdf("V1/A/A.pdf", new byte[] {1});
    storage.putPdf("V1/A/A.pdf", new byte[] {2, 3});

    try (InputStream in = storage.open("V1/A/A.pdf")) {
      assertThat(in.readAllBytes()).containsExactly(2, 3);
    }
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenPutChangelogGivenJsonThenItIsStoredUnchanged() throws IOException {
    storage.putChangelog("V1/changelogs/2026-10-20T04:00:00Z-pdf.json", "{\"changed\":[]}");

    try (InputStream in = storage.open("V1/changelogs/2026-10-20T04:00:00Z-pdf.json")) {
      assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8))
          .isEqualTo("{\"changed\":[]}");
    }
  }
}
