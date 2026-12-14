package de.bund.digitalservice.ris.pdf.config;

import de.bund.digitalservice.ris.pdf.common.api.RisException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Resolves the configured buckets from {@link PdfProperties}. */
@Component
public class BucketRegistry {

  private final List<Bucket> buckets;
  private final Map<Bucket, BucketConfig> configs;

  /**
   * Builds the registry from the configured buckets.
   *
   * @param properties service configuration
   */
  public BucketRegistry(PdfProperties properties) {
    Map<Bucket, BucketConfig> resolved = new LinkedHashMap<>();
    for (BucketConfig config : properties.buckets()) {
      resolved.put(new Bucket(config.documentType(), config.name(), config.prefix()), config);
    }
    this.configs = Map.copyOf(resolved);
    this.buckets = List.copyOf(resolved.keySet());
  }

  /**
   * All configured buckets.
   *
   * @return all buckets to scan
   */
  public List<Bucket> activeBuckets() {
    return buckets;
  }

  /**
   * Looks up a bucket by name and prefix.
   *
   * @param bucketName S3 bucket name
   * @param prefix key prefix
   * @return the matching bucket
   * @throws RisException if the bucket is not configured
   */
  public Bucket get(String bucketName, String prefix) {
    return buckets.stream()
        .filter(b -> b.name().equals(bucketName) && b.prefix().equals(prefix))
        .findFirst()
        .orElseThrow(() ->
            new RisException("Unknown bucket %s with prefix %s".formatted(bucketName, prefix)));
  }

  /**
   * Returns the connection settings of a bucket.
   *
   * @param bucket a bucket of this registry
   * @return its configuration including credentials
   */
  public BucketConfig configOf(Bucket bucket) {
    return configs.get(bucket);
  }
}
