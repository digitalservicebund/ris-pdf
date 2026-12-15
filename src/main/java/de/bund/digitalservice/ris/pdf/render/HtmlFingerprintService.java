package de.bund.digitalservice.ris.pdf.render;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

/** Creates stable fingerprints of the HTML that is used to generate a PDF. */
@Component
public class HtmlFingerprintService {

  private static final String FINGERPRINT_VERSION = "html-fingerprint-v1";

  /**
   * Hashes rendered HTML after removing configured volatile metadata.
   *
   * @param html rendered HTML
   * @param ignoredXpaths XPath expressions identifying nodes to remove before hashing
   * @return SHA-256 fingerprint
   */
  public String fingerprint(String html, List<String> ignoredXpaths) {
    Document document = Jsoup.parse(html);
    document.outputSettings().prettyPrint(false);
    removeIgnoredNodes(document, ignoredXpaths);

    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(
                  (FINGERPRINT_VERSION + "\n" + document.outerHtml())
                      .getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new RisException("Cannot create HTML fingerprint", e);
    }
  }

  private void removeIgnoredNodes(Document document, List<String> ignoredXpaths) {
    for (String xpath : ignoredXpaths) {
      document.selectXpath(xpath).remove();
    }
  }
}
