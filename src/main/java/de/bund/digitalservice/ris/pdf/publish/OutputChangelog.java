package de.bund.digitalservice.ris.pdf.publish;

import java.util.Collection;
import java.util.List;

/**
 * Content of a {@code -pdf} changelog written by this service.
 *
 * @param changed keys of the published PDFs, without duplicates and sorted
 */
public record OutputChangelog(List<String> changed) {

  /**
   * Creates a changelog from PDF keys.
   *
   * @param pdfKeys keys of the PDFs, duplicates allowed
   * @return the changelog with unique, sorted keys
   */
  public static OutputChangelog of(Collection<String> pdfKeys) {
    return new OutputChangelog(pdfKeys.stream().distinct().sorted().toList());
  }
}
