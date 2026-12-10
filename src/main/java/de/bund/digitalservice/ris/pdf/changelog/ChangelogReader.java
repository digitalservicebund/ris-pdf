package de.bund.digitalservice.ris.pdf.changelog;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import de.bund.digitalservice.ris.pdf.common.api.RisException;
import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.storage.PublicationStorageFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/** Reads an input changelog completely from the start; no cursor is kept. */
@Component
public class ChangelogReader {

  private static final JsonFactory JSON = new JsonFactory();

  private final PublicationStorageFactory storageFactory;

  /**
   * Creates the reader.
   *
   * @param storageFactory access to the bucket storage
   */
  public ChangelogReader(PublicationStorageFactory storageFactory) {
    this.storageFactory = storageFactory;
  }

  /**
   * Streams the {@code changed} paths of a changelog to the consumer without keeping them in
   * memory. {@code deleted} entries are ignored.
   *
   * @param bucket bucket containing the changelog
   * @param changelog changelog to read
   * @param onChanged receives each changed path
   * @return the value of {@code change_all}, false if absent
   * @throws RisException if the changelog cannot be read or parsed; it must then be read again from
   *     the start
   */
  public boolean readChanged(Bucket bucket, ChangelogKey changelog, Consumer<String> onChanged) {
    try (InputStream in = storageFactory.forBucket(bucket).open(changelog.s3Key());
        JsonParser parser = JSON.createParser(in)) {
      return parse(parser, onChanged);
    } catch (IOException e) {
      throw new RisException("Cannot parse changelog " + changelog.s3Key(), e);
    }
  }

  private static boolean parse(JsonParser parser, Consumer<String> onChanged) throws IOException {
    boolean changeAll = false;
    if (parser.nextToken() != JsonToken.START_OBJECT) {
      throw new IOException("Changelog is not a JSON object");
    }
    while (parser.nextToken() == JsonToken.FIELD_NAME) {
      String field = parser.currentName();
      JsonToken value = parser.nextToken();
      if ("changed".equals(field) && value == JsonToken.START_ARRAY) {
        JsonToken element;
        while ((element = parser.nextToken()) != JsonToken.END_ARRAY) {
          if (element == null) {
            throw new IOException("Unexpected end of changelog");
          }
          if (element == JsonToken.VALUE_STRING) {
            onChanged.accept(parser.getText());
          } else {
            parser.skipChildren();
          }
        }
      } else if ("change_all".equals(field) && value.isBoolean()) {
        changeAll = parser.getBooleanValue();
      } else {
        parser.skipChildren();
      }
    }
    return changeAll;
  }
}
