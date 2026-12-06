package dev.polewski.hittelemetry.ingestion;

import dev.polewski.hittelemetry.ingestion.csv.FileContents;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Lifecycle of an import job: PENDING -> PROCESSING -> COMPLETED | FAILED. */
sealed interface ImportStatus {

    record Pending() implements ImportStatus {}

    record Processing() implements ImportStatus {}

    /** @param contents what the file held; null for jobs completed before it was recorded */
    record Completed(int totalRows, int insertedRows, int duplicateRows, @Nullable FileContents contents,
            Instant completedAt) implements ImportStatus {}

    record Failed(String errorMessage, Instant completedAt) implements ImportStatus {}

    default String code() {
        return switch (this) {
            case Pending _ -> "PENDING";
            case Processing _ -> "PROCESSING";
            case Completed _ -> "COMPLETED";
            case Failed _ -> "FAILED";
        };
    }

    default boolean isTerminal() {
        return switch (this) {
            case Pending _, Processing _ -> false;
            case Completed _, Failed _ -> true;
        };
    }
}
