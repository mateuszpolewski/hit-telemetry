package dev.polewski.hittelemetry.ingestion;

import io.awspring.cloud.s3.S3Template;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fails PENDING jobs whose file never arrived: once the pre-signed URL has expired (plus a grace period
 * for in-flight uploads and SQS delivery) no upload can succeed, so the job would otherwise wait forever.
 * Jobs whose object does exist are left to the worker.
 */
@Component
class AbandonedUploadSweeper {

    static final String REASON = "The file was not uploaded before the upload link expired. Please upload it again.";

    private static final Logger log = LoggerFactory.getLogger(AbandonedUploadSweeper.class);

    private final ImportJobRepository repository;
    private final S3Template s3Template;
    private final IngestionProperties properties;
    private final TransactionTemplate transactions;
    private final Clock clock;

    AbandonedUploadSweeper(ImportJobRepository repository, S3Template s3Template, IngestionProperties properties,
            TransactionTemplate transactions, Clock clock) {
        this.repository = repository;
        this.s3Template = s3Template;
        this.properties = properties;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${hit.ingestion.abandoned-upload-check-interval}",
            fixedDelayString = "${hit.ingestion.abandoned-upload-check-interval}")
    void expireAbandonedUploads() {
        var cutoff = clock.instant().minus(properties.uploadUrlTtl()).minus(properties.abandonedUploadGrace());
        var candidates = repository.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                new ImportStatus.Pending().code(), cutoff);
        var expired = 0;
        for (var job : candidates) {
            if (s3Template.objectExists(properties.bucket(), job.s3Key())) {
                continue;
            }
            if (Boolean.TRUE.equals(transactions.execute(_ -> expire(job.s3Key())))) {
                expired++;
            }
        }
        if (expired > 0) {
            log.info("Expired {} import job(s) whose upload never arrived", expired);
        }
    }

    /** Re-checks under the row lock: the worker may have picked the job up since it was selected. */
    private boolean expire(String s3Key) {
        return repository.findByS3KeyForUpdate(s3Key)
                .filter(job -> job.status() instanceof ImportStatus.Pending)
                .map(job -> {
                    job.fail(REASON, clock.instant());
                    return true;
                })
                .orElse(false);
    }
}
