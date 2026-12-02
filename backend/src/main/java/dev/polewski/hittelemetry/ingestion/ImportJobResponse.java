package dev.polewski.hittelemetry.ingestion;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record ImportJobResponse(
        UUID id,
        String originalFilename,
        String status,
        @Nullable Integer totalRows,
        @Nullable Integer insertedRows,
        @Nullable Integer duplicateRows,
        @Nullable String errorMessage,
        Instant createdAt,
        @Nullable Instant completedAt) {

    static ImportJobResponse from(ImportJob job) {
        var status = job.status();
        return switch (status) {
            case ImportStatus.Pending _, ImportStatus.Processing _ -> new ImportJobResponse(job.getId(),
                    job.originalFilename(), status.code(), null, null, null, null, job.createdAt(), null);
            case ImportStatus.Completed c -> new ImportJobResponse(job.getId(), job.originalFilename(), status.code(),
                    c.totalRows(), c.insertedRows(), c.duplicateRows(), null, job.createdAt(), c.completedAt());
            case ImportStatus.Failed f -> new ImportJobResponse(job.getId(), job.originalFilename(), status.code(),
                    null, null, null, f.errorMessage(), job.createdAt(), f.completedAt());
        };
    }
}
