package de.bund.digitalservice.ris.pdf.scan;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnit;
import de.bund.digitalservice.ris.pdf.document.DocumentationUnitResolver;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorage;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import de.bund.digitalservice.ris.pdf.work.PdfWorkQueue;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("RISDEV-9854")
@ExtendWith(MockitoExtension.class)
class FullBucketScannerTest {

  @Mock private PublicationStorageFactory storageFactory;
  @Mock private PublicationStorage storage;
  @Mock private PdfWorkQueue queue;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, "bucket", "V1/");

  @Test
  @Issue("RISDEV-13410")
  void testWhenScanAllGivenMixedFilesThenOnlyDocumentationUnitXmlsAreQueuedEvenWithExistingPdf() {
    when(storageFactory.forBucket(bucket)).thenReturn(storage);
    when(storage.listKeys("V1/"))
        .thenReturn(
            Stream.of(
                "V1/A/A.xml",
                "V1/A/A.pdf",
                "V1/A/image.png",
                "V1/B/B.xml",
                "V1/changelogs/2026-10-20T04:40:59Z.json"));
    var scanner = new FullBucketScanner(storageFactory, new DocumentationUnitResolver(), queue);

    scanner.scanAll(bucket, "V1/changelogs/c.json");

    verify(queue).enqueue(new DocumentationUnit(bucket, "V1/A/A.xml"), "V1/changelogs/c.json");
    verify(queue).enqueue(new DocumentationUnit(bucket, "V1/B/B.xml"), "V1/changelogs/c.json");
    verifyNoMoreInteractions(queue);
  }
}
