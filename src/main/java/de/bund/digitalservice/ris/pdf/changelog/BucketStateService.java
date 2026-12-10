package de.bund.digitalservice.ris.pdf.changelog;

import de.bund.digitalservice.ris.pdf.config.Bucket;
import java.time.Clock;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and advances the input changelog checkpoint of a bucket. */
@Service
@RequiredArgsConstructor
public class BucketStateService {

  private final BucketStateRepository repository;
  private final Clock clock;

  /**
   * Returns the last fully processed input changelog.
   *
   * @param bucket bucket to look up
   * @return the changelog key, or empty if no changelog has been fully processed yet
   */
  @Transactional(readOnly = true)
  public Optional<String> checkpoint(Bucket bucket) {
    return repository
        .findById(new BucketState.Key(bucket.name(), bucket.prefix()))
        .map(BucketState::getLastProcessedChangelogKey);
  }

  /**
   * Advances the checkpoint. Must only be called after all candidates of the changelog were durably
   * stored.
   *
   * @param bucket bucket the changelog belongs to
   * @param changelogKey key of the fully processed changelog
   */
  @Transactional
  public void advanceCheckpoint(Bucket bucket, String changelogKey) {
    BucketState state =
        repository
            .findById(new BucketState.Key(bucket.name(), bucket.prefix()))
            .orElseGet(() -> new BucketState(bucket.name(), bucket.prefix(), clock.instant()));
    state.advanceTo(changelogKey, clock.instant());
    repository.save(state);
  }
}
