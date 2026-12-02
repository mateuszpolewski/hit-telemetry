package dev.polewski.hittelemetry.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.awspring.cloud.s3.S3Template;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;

class AbandonedUploadSweeperTest {

    private static final Instant NOW = Instant.parse("2026-03-14T18:00:00Z");
    private static final Instant CUTOFF = NOW.minus(Duration.ofMinutes(15));

    private final ImportJobRepository repository = mock(ImportJobRepository.class);
    private final S3Template s3Template = mock(S3Template.class);
    private AbandonedUploadSweeper sweeper;

    @BeforeEach
    void setUp() {
        var properties = new IngestionProperties("bucket", "imports/", "queue", Duration.ofMinutes(10),
                Duration.ofMinutes(5), DataSize.ofMegabytes(10), 3);
        sweeper = new AbandonedUploadSweeper(repository, s3Template, properties,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private ImportJob pendingJob(String key) {
        var job = ImportJob.create(UUID.randomUUID(), UUID.randomUUID(), key, "h.csv", CUTOFF.minusSeconds(1));
        when(repository.findByS3KeyForUpdate(key)).thenReturn(Optional.of(job));
        return job;
    }

    private void candidates(ImportJob... jobs) {
        when(repository.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc("PENDING", CUTOFF))
                .thenReturn(List.of(jobs));
    }

    @Test
    void failsPendingJobsWhoseUploadNeverArrived() {
        var job = pendingJob("imports/u/a.csv");
        candidates(job);

        sweeper.expireAbandonedUploads();

        assertThat(job.status()).isEqualTo(new ImportStatus.Failed(AbandonedUploadSweeper.REASON, NOW));
    }

    @Test
    void leavesJobsWhoseFileExistsToTheWorker() {
        var job = pendingJob("imports/u/b.csv");
        candidates(job);
        when(s3Template.objectExists("bucket", "imports/u/b.csv")).thenReturn(true);

        sweeper.expireAbandonedUploads();

        assertThat(job.status()).isInstanceOf(ImportStatus.Pending.class);
        verify(repository, never()).findByS3KeyForUpdate("imports/u/b.csv");
    }

    @Test
    void skipsJobsTheWorkerStartedInTheMeantime() {
        var job = pendingJob("imports/u/c.csv");
        candidates(job);
        job.start();

        sweeper.expireAbandonedUploads();

        assertThat(job.status()).isInstanceOf(ImportStatus.Processing.class);
    }
}
