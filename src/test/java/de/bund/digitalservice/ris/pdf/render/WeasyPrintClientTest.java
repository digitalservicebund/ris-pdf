package de.bund.digitalservice.ris.pdf.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.metrics.PdfMonitoringMetrics;
import de.bund.digitalservice.ris.pdf.util.TestFixtures;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@Epic("RISDEV-9854")
class WeasyPrintClientTest {

  private MockRestServiceServer server;
  private WeasyPrintClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client =
        new WeasyPrintClient(
            builder,
            TestFixtures.properties(),
            mock(WeasyPrintRateLimiter.class),
            mock(PdfMonitoringMetrics.class));
  }

  @Nested
  class ToPdfA2a {

    @Test
    @Issue("RISDEV-13410")
    void testToString_weasyPrintProperties_credentialsAreRedacted() {
      String rendered = TestFixtures.properties().weasyPrint().toString();

      assertThat(rendered).doesNotContain("weasy-user").doesNotContain("weasy-password");
    }

    @Test
    @Issue("RISDEV-13410")
    void testToPdfA2a_html_postsToConvertEndpointAndReturnsPdf() {
      server
          .expect(requestTo(org.hamcrest.Matchers.startsWith("http://weasyprint/convert/html")))
          .andExpect(
              header(
                  HttpHeaders.AUTHORIZATION,
                  "Basic "
                      + Base64.getEncoder()
                          .encodeToString(
                              "weasy-user:weasy-password".getBytes(StandardCharsets.ISO_8859_1))))
          .andExpect(queryParam("pdf_variant", "pdf/a-2a"))
          .andExpect(content().string("<html/>"))
          .andRespond(withSuccess(new byte[] {1, 2}, MediaType.APPLICATION_PDF));

      assertThat(client.toPdfA2a("<html/>")).containsExactly(1, 2);
      server.verify();
    }

    @Test
    @Issue("RISDEV-13410")
    void testToPdfA2a_serverError_throwsRisException() {
      server
          .expect(requestTo(org.hamcrest.Matchers.startsWith("http://weasyprint/")))
          .andRespond(withServerError());

      assertThatThrownBy(() -> client.toPdfA2a("<html/>")).isInstanceOf(RisException.class);
    }

    @Test
    @Issue("RISDEV-13410")
    void testToPdfA2a_emptyBody_throwsRisException() {
      server
          .expect(requestTo(org.hamcrest.Matchers.startsWith("http://weasyprint/")))
          .andRespond(withSuccess(new byte[0], MediaType.APPLICATION_PDF));

      assertThatThrownBy(() -> client.toPdfA2a("<html/>")).isInstanceOf(RisException.class);
    }
  }
}
