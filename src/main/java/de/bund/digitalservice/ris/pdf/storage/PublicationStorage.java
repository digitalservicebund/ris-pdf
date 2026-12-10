package de.bund.digitalservice.ris.pdf.storage;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * Access to one publication bucket. Technical S3 failures are translated to {@link RisException}.
 */
public class PublicationStorage {

  private final S3Client s3Client;
  private final String bucketName;

  /**
   * Creates the storage for one bucket.
   *
   * @param s3Client client authorized for the bucket
   * @param bucketName S3 bucket name
   */
  public PublicationStorage(S3Client s3Client, String bucketName) {
    this.s3Client = s3Client;
    this.bucketName = bucketName;
  }

  /**
   * Lists all keys below a prefix. The stream is lazy and fetches pages on demand, so large buckets
   * are not held in memory.
   *
   * @param prefix key prefix
   * @return keys in lexicographic order
   */
  public Stream<String> listKeys(String prefix) {
    return listKeys(prefix, null);
  }

  /**
   * Lists keys below a prefix, optionally starting after an exclusive key in S3 lexicographic
   * order. A {@code null} start key lists from the beginning.
   *
   * @param prefix key prefix
   * @param startAfter key after which listing starts, or {@code null} to list from the beginning
   * @return keys in lexicographic order
   */
  public Stream<String> listKeys(String prefix, String startAfter) {
    var request = ListObjectsV2Request.builder().bucket(bucketName).prefix(prefix);
    if (startAfter != null) {
      request.startAfter(startAfter);
    }
    return s3Client.listObjectsV2Paginator(request.build()).contents().stream().map(S3Object::key);
  }

  /**
   * Opens an object for reading; the caller must close the stream.
   *
   * @param key object key
   * @return the content stream
   */
  public InputStream open(String key) {
    return get(key).content();
  }

  /**
   * Opens an object and returns its S3-reported content type.
   *
   * @param key object key
   * @return the content stream and content type
   */
  public S3FileResource get(String key) {
    try {
      var response =
          s3Client.getObject(GetObjectRequest.builder().bucket(bucketName).key(key).build());
      return new S3FileResource(response, response.response().contentType());
    } catch (S3Exception e) {
      throw new RisException("Cannot read %s from bucket %s".formatted(key, bucketName), e);
    }
  }

  /** S3 object stream and the content type reported by S3. */
  public record S3FileResource(InputStream content, String contentType) implements AutoCloseable {

    @Override
    public void close() throws IOException {
      content.close();
    }
  }

  /**
   * Checks via {@code HeadObject} whether an object exists.
   *
   * @param key object key
   * @return true if the object exists
   */
  public boolean exists(String key) {
    try {
      s3Client.headObject(HeadObjectRequest.builder().bucket(bucketName).key(key).build());
      return true;
    } catch (NoSuchKeyException e) {
      return false;
    } catch (S3Exception e) {
      if (e.statusCode() == 404) {
        return false;
      }
      throw new RisException("Cannot check %s in bucket %s".formatted(key, bucketName), e);
    }
  }

  /**
   * Writes a PDF, overwriting an existing object at the same key.
   *
   * @param key object key
   * @param content PDF bytes
   */
  public void putPdf(String key, byte[] content) {
    put(key, content, "application/pdf");
  }

  /**
   * Writes a changelog JSON file.
   *
   * @param key object key
   * @param json serialized changelog
   */
  public void putChangelog(String key, String json) {
    put(key, json.getBytes(StandardCharsets.UTF_8), "application/json");
  }

  private void put(String key, byte[] content, String contentType) {
    try {
      s3Client.putObject(
          PutObjectRequest.builder().bucket(bucketName).key(key).contentType(contentType).build(),
          RequestBody.fromBytes(content));
    } catch (S3Exception e) {
      throw new RisException("Cannot write %s to bucket %s".formatted(key, bucketName), e);
    }
  }
}
