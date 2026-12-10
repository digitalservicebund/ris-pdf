package de.bund.digitalservice.ris.pdf.changelog;

import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence of {@link BucketState}. */
public interface BucketStateRepository extends JpaRepository<BucketState, BucketState.Key> {}
