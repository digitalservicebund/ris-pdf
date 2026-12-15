package de.bund.digitalservice.ris.pdf.base;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.adobe.testing.s3mock.testcontainers.S3MockContainer;
import com.sun.net.httpserver.HttpServer;
import de.bund.digitalservice.ris.pdf.Application;
import de.bund.digitalservice.ris.pdf.changelog.BucketStateRepository;
import de.bund.digitalservice.ris.pdf.work.PdfWorkRepository;
import io.qameta.allure.Epic;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** Base for integration tests: real PostgreSQL and S3Mock containers, scheduling disabled. */
@Epic("RISDEV-9854")
@SpringBootTest(classes = Application.class)
@Testcontainers
@Import(BaseIntegrationTest.TestClockConfiguration.class)
public abstract class BaseIntegrationTest {

  protected static final String BUCKET = "test-bucket";

  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
  private static final S3MockContainer S3 =
      new S3MockContainer("4.11.0").withInitialBuckets(BUCKET);

  protected static final List<String> WEASYPRINT_REQUESTS = new CopyOnWriteArrayList<>();
  protected static final byte[] FAKE_PDF = "%PDF-fake".getBytes(StandardCharsets.UTF_8);
  private static final AtomicReference<Duration> CLOCK_OFFSET =
      new AtomicReference<>(Duration.ZERO);

  private static final HttpServer WEASYPRINT = startFakeWeasyPrint();

  static {
    POSTGRES.start();
    S3.start();
  }

  private static HttpServer startFakeWeasyPrint() {
    try {
      HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
      server.createContext(
          "/convert/html",
          exchange -> {
            WEASYPRINT_REQUESTS.add(
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "application/pdf");
            exchange.sendResponseHeaders(200, FAKE_PDF.length);
            exchange.getResponseBody().write(FAKE_PDF);
            exchange.close();
          });
      server.start();
      return server;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  protected static final S3Client S3_CLIENT =
      S3Client.builder()
          .endpointOverride(URI.create(S3.getHttpEndpoint()))
          .region(Region.EU_CENTRAL_1)
          .credentialsProvider(
              StaticCredentialsProvider.create(AwsBasicCredentials.create("key", "secret")))
          .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
          .build();

  @Autowired protected PdfWorkRepository pdfWorkRepository;
  @Autowired protected BucketStateRepository bucketStateRepository;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("ris.pdf.buckets[0].document-type", () -> "CASELAW");
    registry.add("ris.pdf.buckets[0].name", () -> BUCKET);
    registry.add("ris.pdf.buckets[0].prefix", () -> "V1/");
    registry.add("ris.pdf.buckets[0].access-key-id", () -> "key");
    registry.add("ris.pdf.buckets[0].secret-access-key", () -> "secret");
    registry.add("ris.pdf.buckets[0].region", () -> "eu-de");
    registry.add("ris.pdf.buckets[0].endpoint", S3::getHttpEndpoint);
    registry.add(
        "ris.pdf.buckets[0].html-fingerprint-ignore-xpaths[0]",
        () -> "//head/meta[@name='dcterms.created']");
    registry.add(
        "ris.pdf.buckets[0].html-fingerprint-ignore-xpaths[1]",
        () -> "//head/meta[@name='dcterms.modified']");
    registry.add(
        "ris.pdf.buckets[0].html-fingerprint-ignore-xpaths[2]",
        () -> "//dl[@class='metadata-pdf']/div[dt[normalize-space(.)='Stand PDF:']]");
    registry.add(
        "ris.pdf.weasy-print.url", () -> "http://localhost:" + WEASYPRINT.getAddress().getPort());
    registry.add("ris.pdf.weasy-print.username", () -> "weasy-user");
    registry.add("ris.pdf.weasy-print.password", () -> "weasy-password");
    registry.add("ris.pdf.weasy-print.rate-limit-per-second", () -> "1000");
    registry.add("ris.pdf.weasy-print.warmup", () -> "0s");
    registry.add("ris.pdf.scheduling-enabled", () -> "false");
  }

  @BeforeEach
  void cleanState() {
    WEASYPRINT_REQUESTS.clear();
    pdfWorkRepository.deleteAllInBatch();
    bucketStateRepository.deleteAllInBatch();
    S3_CLIENT
        .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(BUCKET).build())
        .contents()
        .forEach(o -> S3_CLIENT.deleteObject(b -> b.bucket(BUCKET).key(o.key())));
    CLOCK_OFFSET.set(Duration.ZERO);
  }

  /** Advances the application clock for tests that exercise retries and lease expiration. */
  protected void advanceClock(Duration duration) {
    CLOCK_OFFSET.updateAndGet(offset -> offset.plus(duration));
  }

  protected void putObject(String key, String content) {
    S3_CLIENT.putObject(
        PutObjectRequest.builder().bucket(BUCKET).key(key).build(),
        RequestBody.fromString(content));
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class TestClockConfiguration {

    @Bean
    @Primary
    Clock testClock() {
      Clock clock = mock(Clock.class);
      when(clock.getZone()).thenReturn(ZoneOffset.UTC);
      when(clock.instant()).thenAnswer(invocation -> Instant.now().plus(CLOCK_OFFSET.get()));
      return clock;
    }
  }
}
