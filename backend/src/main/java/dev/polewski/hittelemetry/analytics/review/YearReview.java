package dev.polewski.hittelemetry.analytics.review;

import dev.polewski.hittelemetry.analytics.review.TrainingRhythm.Rhythm;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One calendar year of training. {@code startsAtFirstWorkout} is true when the athlete's history begins in this
 * year, so the year is partial; {@code previousYearWorkouts} is null when there is no earlier year to compare.
 */
record YearReview(
        int year,
        LocalDate firstWorkout,
        LocalDate lastWorkout,
        boolean startsAtFirstWorkout,
        int workouts,
        @Nullable Integer previousYearWorkouts,
        int records,
        int workoutsWithRecord,
        Rhythm rhythm,
        List<Gain> gains,
        Plateaus plateaus,
        @Nullable Integer tutSeconds) {

    /** The exercise's first rated e1RM of the year against its best of the year. */
    record Gain(UUID exerciseId, String name, BigDecimal firstE1rmKg, BigDecimal bestE1rmKg) {}

    /** Plateaus ended by a record during the year, and those still open on its last workout. */
    record Plateaus(int broken, List<Stalled> open) {}

    record Stalled(UUID exerciseId, String name, int sessionsSinceRecord, LocalDate lastRecordDate) {}
}
