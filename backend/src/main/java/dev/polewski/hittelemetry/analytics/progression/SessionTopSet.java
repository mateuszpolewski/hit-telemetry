package dev.polewski.hittelemetry.analytics.progression;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The best set of one exercise in one session: performed sets first, then highest e1RM, weight and reps.
 * It is {@code performed} only when at least one of the exercise's sets in the session was.
 */
record SessionTopSet(
        UUID exerciseId,
        UUID sessionId,
        LocalDate sessionDate,
        BigDecimal weightKg,
        int reps,
        @Nullable Integer tutSeconds,
        @Nullable BigDecimal e1rmKg,
        boolean performed) {

    /** The e1RM that counts for analysis: none for a set that was logged but not performed. */
    @Nullable BigDecimal ratedE1rmKg() {
        return performed ? e1rmKg : null;
    }
}
