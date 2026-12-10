package de.bund.digitalservice.ris.pdf.storage;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import de.bund.digitalservice.ris.pdf.config.BucketConfig;
import de.bund.digitalservice.ris.pdf.config.BucketRegistry;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/** Creates one {@link PublicationStorage} per bucket, each with the bucket's own credentials. */
@Component
public class PublicationStorageFactory {

  private final BucketRegistry registry;
  private final Map<Bucket, PublicationStorage> storages = new ConcurrentHashMap<>();

  /**
   * Creates the factory.
   *
   * @param registry source of the bucket connection settings
   */
  public PublicationStorageFactory(BucketRegistry registry) {
    this.registry = registry;
  }

  /**
   * Returns the storage of a bucket; the S3 client is created once and reused.
   *
   * @param bucket a configured bucket
   * @return its storage
   */
  public PublicationStorage forBucket(Bucket bucket) {
    return storages.computeIfAbsent(bucket, this::create);
  }

  private PublicationStorage create(Bucket bucket) {
    BucketConfig config = registry.configOf(bucket);
    var builder =
        S3Client.builder()
            .region(Region.of(config.region()))
            .credentialsProvider(
                StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(config.accessKeyId(), config.secretAccessKey())));
    if (config.endpoint() != null && !config.endpoint().isBlank()) {
      builder.endpointOverride(URI.create(config.endpoint())).forcePathStyle(true);
    }
    return new PublicationStorage(builder.build(), bucket.name());
  }
}
