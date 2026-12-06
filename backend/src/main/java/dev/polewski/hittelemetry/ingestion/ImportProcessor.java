package dev.polewski.hittelemetry.ingestion;

import dev.polewski.hittelemetry.analytics.WorkoutSetImporter;
import dev.polewski.hittelemetry.ingestion.csv.CsvImportException;
import dev.polewski.hittelemetry.ingestion.csv.ParsedWorkoutLog;
import dev.polewski.hittelemetry.ingestion.csv.WorkoutCsvParser;
import io.awspring.cloud.s3.S3Template;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Runs one import: PENDING/PROCESSING -> parse -> insert sets + COMPLETED in a single transaction.
 * Safe to run any number of times for the same key: terminal jobs are skipped and set inserts are
 * idempotent on {@code (user_id, row_hash)}.
 */
@Component
class ImportProcessor {

    private static final Logger log = LoggerFactory.getLogger(ImportProcessor.class);

    private final ImportJobRepository repository;
    private final WorkoutSetImporter workoutSetImporter;
    private final S3Template s3Template;
    private final IngestionProperties properties;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final WorkoutCsvParser parser = new WorkoutCsvParser();

    ImportProcessor(ImportJobRepository repository, WorkoutSetImporter workoutSetImporter, S3Template s3Template,
            IngestionProperties properties, TransactionTemplate transactions, Clock clock) {
        this.repository = repository;
        this.workoutSetImporter = workoutSetImporter;
        this.s3Template = s3Template;
        this.properties = properties;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * @param receiveCount SQS approximate receive count of the triggering message
     * @throws RuntimeException on transient failures, so SQS redelivers the message
     */
    void process(String s3Key, int receiveCount) {
        if (!Boolean.TRUE.equals(transactions.execute(_ -> start(s3Key)))) {
            return;
        }
        try {
            var workoutLog = download(s3Key);
            transactions.executeWithoutResult(_ -> complete(s3Key, workoutLog));
        } catch (CsvImportException e) {
            log.info("Import {} rejected: {}", s3Key, e.getMessage());
            fail(s3Key, e.getMessage());
        } catch (RuntimeException e) {
            if (receiveCount >= properties.maxReceiveCount()) {
                log.error("Import {} failed on final attempt {}", s3Key, receiveCount, e);
                fail(s3Key, "Import failed after %d attempts".formatted(receiveCount));
            } else {
                log.warn("Import {} failed on attempt {}, will retry", s3Key, receiveCount, e);
            }
            throw e;
        }
    }

    private boolean start(String s3Key) {
        var job = repository.findByS3KeyForUpdate(s3Key).orElse(null);
        if (job == null) {
            log.warn("No import job registered for object {}; ignoring", s3Key);
            return false;
        }
        if (job.status().isTerminal()) {
            log.info("Import job {} already {}; skipping redelivery", job.getId(), job.status().code());
            return false;
        }
        job.start();
        return true;
    }

    private void complete(String s3Key, ParsedWorkoutLog workoutLog) {
        var job = repository.findByS3KeyForUpdate(s3Key).orElseThrow();
        if (job.status().isTerminal()) {
            return;
        }
        var summary = workoutSetImporter.importSets(job.userId(), job.getId(), workoutLog.sets());
        job.complete(workoutLog.totalRows(), summary.inserted(), summary.duplicates(), workoutLog.contents(),
                clock.instant());
        log.info("Import job {} completed: {} file, {} rows, {} inserted, {} duplicates", job.getId(),
                workoutLog.format(), workoutLog.totalRows(), summary.inserted(), summary.duplicates());
    }

    private void fail(String s3Key, String reason) {
        transactions.executeWithoutResult(_ -> repository.findByS3KeyForUpdate(s3Key)
                .filter(job -> !job.status().isTerminal())
                .ifPresent(job -> job.fail(reason, clock.instant())));
    }

    private ParsedWorkoutLog download(String s3Key) {
        try {
            var resource = s3Template.download(properties.bucket(), s3Key);
            if (resource.contentLength() > properties.maxFileSize().toBytes()) {
                throw new CsvImportException("File exceeds the %d MB limit"
                        .formatted(properties.maxFileSize().toMegabytes()));
            }
            try (var reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                return parser.parse(reader);
            }
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                throw new CsvImportException("Uploaded file no longer exists", e);
            }
            throw e;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
