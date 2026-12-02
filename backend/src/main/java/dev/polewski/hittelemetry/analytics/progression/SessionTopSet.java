package dev.polewski.hittelemetry.analytics.progression;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The best set of one exercise in one session (highest e1RM, then weight, then reps). */
record SessionTopSet(
        UUID exerciseId,
        UUID sessionId,
        LocalDate sessionDate,
        BigDecimal weightKg,
        int reps,
        @Nullable Integer tutSeconds,
        @Nullable BigDecimal e1rmKg) {}
