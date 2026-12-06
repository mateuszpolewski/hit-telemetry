package dev.polewski.hittelemetry.analytics.sessions;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response shapes of the session API. */
final class SessionMessages {

    static final int MAX_NOTES_LENGTH = 2000;
    static final int MAX_TUT_SECONDS = 3600;

    private SessionMessages() {}

    record SetDetail(
            UUID id,
            UUID exerciseId,
            String exerciseName,
            BigDecimal weightKg,
            int reps,
            @Nullable Integer tutSeconds,
            @Nullable BigDecimal e1rmKg,
            boolean reachedFailure,
            int setOrder,
            @Nullable String notes,
            boolean performed) {}

    record SessionDetail(UUID id, LocalDate date, @Nullable String notes, List<SetDetail> sets) {}

    /** Replaces the session's post-workout notes; {@code null} or blank clears them. */
    record UpdateSessionRequest(@Nullable @Size(max = MAX_NOTES_LENGTH) String notes) {

        @Nullable String normalizedNotes() {
            return notes == null || notes.isBlank() ? null : notes.strip();
        }
    }

    /** Replaces the set's time under tension; {@code null} clears it. */
    record UpdateSetRequest(@Nullable @PositiveOrZero @Max(MAX_TUT_SECONDS) Integer tutSeconds) {}

    /** Whether the set was actually done, as opposed to logged (e.g. copied forward) without doing it. */
    record UpdatePerformedRequest(@NotNull Boolean performed) {}

    /**
     * Marks every set of one exercise in sessions dated {@code from}..{@code to} (inclusive) as performed or
     * not, e.g. to exclude weeks that were copied forward in the tracking app.
     */
    record UpdatePerformedRangeRequest(@NotNull LocalDate from, @NotNull LocalDate to, @NotNull Boolean performed) {

        @AssertTrue(message = "must not be before from")
        boolean isTo() {
            return from == null || to == null || !to.isBefore(from);
        }
    }

    /** How many sets and sessions actually changed; sets that already had the requested flag are not counted. */
    record PerformedRangeResult(int updatedSets, int updatedSessions) {}
}
