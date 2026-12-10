package de.bund.digitalservice.ris.pdf.changelog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;

/**
 * Content of a changelog file, used for reading input changelogs and for writing the {@code -pdf}
 * changelogs of this service. Empty lists and {@code change_all=false} are not written.
 *
 * @param changed keys of added or changed objects
 * @param deleted keys of deleted objects
 * @param changeAll whether the whole bucket has to be processed again
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Changelog(
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> changed,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> deleted,
    @JsonProperty("change_all") @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean changeAll) {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  /** Replaces missing lists by empty ones. */
  public Changelog {
    changed = changed == null ? List.of() : List.copyOf(changed);
    deleted = deleted == null ? List.of() : List.copyOf(deleted);
  }

  /**
   * Creates a changelog that only lists changed keys.
   *
   * @param keys changed keys, duplicates allowed
   * @return the changelog with unique, sorted keys
   */
  public static Changelog ofChanged(Collection<String> keys) {
    return new Changelog(keys.stream().distinct().sorted().toList(), List.of(), false);
  }

  /**
   * Parses a changelog; unknown fields are ignored.
   *
   * @param json changelog content, closed by the caller
   * @return the parsed changelog
   * @throws RisException if the content is not a valid changelog
   */
  public static Changelog parse(InputStream json) {
    try {
      return MAPPER.readValue(json, Changelog.class);
    } catch (IOException e) {
      throw new RisException("Cannot parse changelog", e);
    }
  }

  /**
   * Serializes the changelog.
   *
   * @return the JSON content
   * @throws RisException if serialization fails
   */
  public String toJson() {
    try {
      return MAPPER.writeValueAsString(this);
    } catch (IOException e) {
      throw new RisException("Cannot serialize changelog", e);
    }
  }
}
