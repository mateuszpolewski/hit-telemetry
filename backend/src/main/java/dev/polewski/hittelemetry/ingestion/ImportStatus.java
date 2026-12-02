package dev.polewski.hittelemetry.ingestion;

import java.time.Instant;

/** Lifecycle of an import job: PENDING -> PROCESSING -> COMPLETED | FAILED. */
sealed interface ImportStatus {

    record Pending() implements ImportStatus {}

    record Processing() implements ImportStatus {}

    record Completed(int totalRows, int insertedRows, int duplicateRows, Instant completedAt) implements ImportStatus {}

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
