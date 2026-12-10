package de.bund.digitalservice.ris.pdf.changelog;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Progress checkpoint per bucket and prefix. A {@code null} checkpoint means that no input
 * changelog has been fully processed yet, so all existing changelogs still have to be read.
 */
@Entity
@Table(name = "pdf_bucket_state")
@IdClass(BucketState.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BucketState {

  /** Composite primary key of {@link BucketState}. */
  public record Key(String bucketName, String prefix) implements Serializable {}

  @Id private String bucketName;
  @Id private String prefix;
  private String lastProcessedChangelogKey;
  private Instant updatedAt;

  /**
   * Creates the state of a bucket that has not processed any changelog yet.
   *
   * @param bucketName S3 bucket name
   * @param prefix key prefix
   * @param now creation time
   */
  public BucketState(String bucketName, String prefix, Instant now) {
    this.bucketName = bucketName;
    this.prefix = prefix;
    this.updatedAt = now;
  }

  /**
   * Moves the checkpoint forward after a changelog was fully taken over.
   *
   * @param changelogKey key of the last fully processed input changelog
   * @param now time of the update
   */
  public void advanceTo(String changelogKey, Instant now) {
    this.lastProcessedChangelogKey = changelogKey;
    this.updatedAt = now;
  }
}
