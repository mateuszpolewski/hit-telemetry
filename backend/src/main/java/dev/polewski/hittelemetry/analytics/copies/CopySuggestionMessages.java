package dev.polewski.hittelemetry.analytics.copies;

import dev.polewski.hittelemetry.analytics.copies.CopyRunDetector.SetValue;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Request and response shapes of the copy suggestion API. */
final class CopySuggestionMessages {

    private CopySuggestionMessages() {}

    /**
     * A suspected copy-paste run: the copies dated {@code from}..{@code to} repeat the sets of the session on
     * {@code originalDate} exactly.
     */
    record CopySuggestion(
            UUID exerciseId,
            String exerciseName,
            LocalDate originalDate,
            LocalDate from,
            LocalDate to,
            int sessionCount,
            List<SetValue> sets) {}

    /** A run confirmed as real training, up to and including {@code to}; undoing it suggests the run again. */
    record DismissedRun(UUID exerciseId, String exerciseName, LocalDate originalDate, LocalDate to) {}

    /** Confirms a suggested run as real training, up to and including {@code to}. */
    record DismissRequest(@NotNull UUID exerciseId, @NotNull LocalDate originalDate, @NotNull LocalDate to) {

        @AssertTrue(message = "must not be before originalDate")
        boolean isTo() {
            return originalDate == null || to == null || !to.isBefore(originalDate);
        }
    }
}
