package de.bund.digitalservice.ris.pdf.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.bund.digitalservice.ris.pdf.base.BaseIntegrationTest;
import de.bund.digitalservice.ris.pdf.changelog.BucketStateService;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import de.bund.digitalservice.ris.pdf.scan.ChangelogScanner;
import de.bund.digitalservice.ris.pdf.work.PdfWork;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Epic("RISDEV-9854")
class ChangelogScannerIntegrationTest extends BaseIntegrationTest {

  private static final String C1 = "V1/changelogs/2026-10-20T04:00:00Z.json";
  private static final String C2 = "V1/changelogs/2026-10-20T05:00:00Z.json";
  private static final String C3 = "V1/changelogs/2026-10-20T06:00:00Z.json";
  private static final String PDF_CHANGELOG = "V1/changelogs/2026-10-20T07:00:00Z-pdf.json";

  @Autowired private ChangelogScanner scanner;
  @Autowired private BucketStateService bucketState;

  private final Bucket bucket = new Bucket(DocumentType.CASELAW, BUCKET, "V1/");

  private List<String> queuedSources() {
    return pdfWorkRepository.findAll().stream().map(PdfWork::getSourceXmlKey).sorted().toList();
  }

  @Test
  @Issue("RISDEV-13410")
  void testScan_noCheckpoint_allChangelogsAreProcessedButOnlyDocumentationUnitsQueued() {
    putObject(C1, "{\"changed\":[\"A/A.xml\",\"A/image.png\"],\"deleted\":[\"D/D.xml\"]}");
    putObject(C2, "{\"changed\":[\"B/B.xml\"]}");
    putObject(PDF_CHANGELOG, "{\"changed\":[\"P/P.pdf\"]}");

    scanner.scan(bucket);

    assertThat(queuedSources()).containsExactly("V1/A/A.xml", "V1/B/B.xml");
    assertThat(bucketState.checkpoint(bucket)).contains(PDF_CHANGELOG);
  }

  @Test
  @Issue("RISDEV-13410")
  void testScan_prefixRelativeChangedPaths_areResolvedWithBucketPrefix() {
    putObject(
        C1,
        "{\"changed\":[\"WBRE202600436/WBRE202600436.xml\",\"WBRE202600436/WBRE202600436.html\"]}");

    scanner.scan(bucket);

    assertThat(queuedSources()).containsExactly("V1/WBRE202600436/WBRE202600436.xml");
  }

  @Test
  @Issue("RISDEV-13410")
  void testScan_checkpoint_onlyLaterS3KeysAreProcessed() {
    putObject(C1, "{\"changed\":[\"A/A.xml\"]}");
    putObject(C2, "{\"changed\":[\"B/B.xml\"]}");
    bucketState.advanceCheckpoint(bucket, C1);

    scanner.scan(bucket);

    assertThat(queuedSources()).containsExactly("V1/B/B.xml");
  }

  @Test
  @Issue("RISDEV-13410")
  void testScan_changeAll_wholeBucketIsQueuedAndCheckpointJumpsToLastSnapshotKey() {
    putObject("V1/A/A.xml", "<a/>");
    putObject("V1/A/A.pdf", "pdf");
    putObject("V1/B/B.xml", "<b/>");
    putObject(C1, "{\"change_all\":true}");
    putObject(C2, "{\"changed\":[\"Z/Z.xml\"]}");

    scanner.scan(bucket);

    assertThat(queuedSources()).containsExactly("V1/A/A.xml", "V1/B/B.xml");
    assertThat(bucketState.checkpoint(bucket)).contains(C2);
  }

  @Test
  @Issue("RISDEV-13410")
  void testScan_brokenChangelog_checkpointStaysAtLastGoodOne() {
    putObject(C1, "{\"changed\":[\"A/A.xml\"]}");
    putObject(C2, "{\"changed\":[\"B/B.xml\",");
    putObject(C3, "{\"changed\":[\"C/C.xml\"]}");

    assertThatThrownBy(() -> scanner.scan(bucket)).isInstanceOf(RisException.class);

    assertThat(bucketState.checkpoint(bucket)).isEqualTo(Optional.of(C1));
    assertThat(queuedSources()).doesNotContain("V1/C/C.xml");
  }
}
