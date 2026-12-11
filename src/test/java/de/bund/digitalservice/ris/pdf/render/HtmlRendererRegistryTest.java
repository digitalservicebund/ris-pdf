package de.bund.digitalservice.ris.pdf.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import de.bund.digitalservice.ris.pdf.config.DocumentType;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@Epic("RISDEV-9854")
class HtmlRendererRegistryTest {

  private final HtmlRenderer caselaw = mock(HtmlRenderer.class);
  private final BucketRegistry buckets = mock(BucketRegistry.class);

  @Nested
  class Construction {

    @Test
    @Issue("RISDEV-13410")
    void testConstruction_configuredTypeWithoutRenderer_failsAtStartup() {
      when(buckets.activeBuckets()).thenReturn(List.of(new Bucket(DocumentType.NORMS, "b", "V1/")));
      when(caselaw.supports(DocumentType.NORMS)).thenReturn(false);

      var renderers = List.of(caselaw);

      assertThatThrownBy(() -> new HtmlRendererRegistry(renderers, buckets))
          .isInstanceOf(RisException.class);
    }
  }

  @Nested
  class ForType {

    @Test
    @Issue("RISDEV-13410")
    void testForType_supportedType_returnsRenderer() {
      when(buckets.activeBuckets())
          .thenReturn(List.of(new Bucket(DocumentType.CASELAW, "b", "V1/")));
      when(caselaw.supports(DocumentType.CASELAW)).thenReturn(true);

      var registry = new HtmlRendererRegistry(List.of(caselaw), buckets);

      assertThat(registry.forType(DocumentType.CASELAW)).isSameAs(caselaw);
    }
  }
}
