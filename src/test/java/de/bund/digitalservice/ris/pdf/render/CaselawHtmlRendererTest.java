package de.bund.digitalservice.ris.pdf.render;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ClassPathResource;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class CaselawHtmlRendererTest {

  private static final Bucket BUCKET = new Bucket(DocumentType.CASELAW, "bucket", "V1/");
  private static final String XML_KEY = "V1/KORE000000001/KORE000000001.xml";

  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;

  @Test
  @Issue("RISDEV-13410")
  void testToHtml_parentDirectoryImageReference_usesPlaceholderWithoutLoadingImage()
      throws IOException {
    when(storageFactory.forBucket(BUCKET)).thenReturn(storage);
    String xml;
    try (InputStream input =
        new ClassPathResource("fixtures/caselaw-example.xml").getInputStream()) {
      xml =
          new String(input.readAllBytes(), StandardCharsets.UTF_8)
              .replace("src=\"bild.png\"", "src=\"../../outside.png\"");
    }
    var renderer = new CaselawHtmlRenderer(storageFactory);

    renderer.toHtml(
        BUCKET, XML_KEY, new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

    verify(storage, never()).get(anyString());
  }
}
