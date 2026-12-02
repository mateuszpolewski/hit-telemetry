package dev.polewski.hittelemetry.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A single working set handed to analytics by an import. Carries no persistence identity: the
 * {@code rowHash} is the idempotency key, unique per user.
 */
public record NewWorkoutSet(
        LocalDate sessionDate,
        String exerciseDisplayName,
        String exerciseNormalizedName,
        BigDecimal weightKg,
        int reps,
        @Nullable Integer tutSeconds,
        boolean reachedFailure,
        int setOrder,
        @Nullable String notes,
        String rowHash) {

    public NewWorkoutSet {
        Objects.requireNonNull(sessionDate, "sessionDate");
        Objects.requireNonNull(exerciseDisplayName, "exerciseDisplayName");
        Objects.requireNonNull(exerciseNormalizedName, "exerciseNormalizedName");
        Objects.requireNonNull(weightKg, "weightKg");
        Objects.requireNonNull(rowHash, "rowHash");
        if (weightKg.signum() < 0 || reps < 0 || setOrder < 1 || (tutSeconds != null && tutSeconds < 0)) {
            throw new IllegalArgumentException("Invalid workout set values");
        }
    }
}
