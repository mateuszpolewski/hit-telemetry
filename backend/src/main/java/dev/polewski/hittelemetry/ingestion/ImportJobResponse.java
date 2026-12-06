package dev.polewski.hittelemetry.ingestion;

import dev.polewski.hittelemetry.ingestion.csv.FileContents;
import dev.polewski.hittelemetry.ingestion.csv.SourceFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @param sourceFormat app the file was exported from, detected from its header; only once completed, and
 *     null for imports completed before detection existed
 * @param firstSessionDate earliest workout in the file, when completed and it held any sets
 * @param lastSessionDate latest workout in the file, when completed and it held any sets
 */
record ImportJobResponse(
        UUID id,
        String originalFilename,
        String status,
        @Nullable Integer totalRows,
        @Nullable Integer insertedRows,
        @Nullable Integer duplicateRows,
        @Nullable SourceFormat sourceFormat,
        @Nullable LocalDate firstSessionDate,
        @Nullable LocalDate lastSessionDate,
        @Nullable String errorMessage,
        Instant createdAt,
        @Nullable Instant completedAt) {

    static ImportJobResponse from(ImportJob job) {
        var status = job.status();
        return switch (status) {
            case ImportStatus.Pending _, ImportStatus.Processing _ -> new ImportJobResponse(job.getId(),
                    job.originalFilename(), status.code(), null, null, null, null, null, null, null, job.createdAt(),
                    null);
            case ImportStatus.Completed c -> {
                @Nullable FileContents contents = c.contents();
                yield new ImportJobResponse(job.getId(), job.originalFilename(), status.code(), c.totalRows(),
                        c.insertedRows(), c.duplicateRows(),
                        contents == null ? null : contents.format(),
                        contents == null ? null : contents.firstSession(),
                        contents == null ? null : contents.lastSession(),
                        null, job.createdAt(), c.completedAt());
            }
            case ImportStatus.Failed f -> new ImportJobResponse(job.getId(), job.originalFilename(), status.code(),
                    null, null, null, null, null, null, f.errorMessage(), job.createdAt(), f.completedAt());
        };
    }
}
