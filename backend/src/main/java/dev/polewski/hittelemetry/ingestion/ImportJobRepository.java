package dev.polewski.hittelemetry.ingestion;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ImportJobRepository extends JpaRepository<ImportJob, UUID> {

    Optional<ImportJob> findByIdAndUserId(UUID id, UUID userId);

    List<ImportJob> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);

    List<ImportJob> findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(String status, Instant cutoff);

    /** Row lock serialises concurrent deliveries of the same S3 event. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from ImportJob j where j.s3Key = :s3Key")
    Optional<ImportJob> findByS3KeyForUpdate(String s3Key);
}
