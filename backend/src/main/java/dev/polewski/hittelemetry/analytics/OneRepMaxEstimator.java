package dev.polewski.hittelemetry.analytics;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Estimated one-rep max using the Epley formula {@code w * (1 + reps / 30)}. A single rep is its own
 * 1RM; sets beyond {@value #MAX_REPS} reps are too far from 1RM effort to extrapolate meaningfully.
 */
public final class OneRepMaxEstimator {

    static final int MAX_REPS = 30;
    private static final BigDecimal THIRTY = BigDecimal.valueOf(30);

    private OneRepMaxEstimator() {}

    public static Optional<BigDecimal> epley(BigDecimal weightKg, int reps) {
        if (weightKg.signum() <= 0 || reps < 1 || reps > MAX_REPS) {
            return Optional.empty();
        }
        if (reps == 1) {
            return Optional.of(weightKg.setScale(2, RoundingMode.HALF_UP));
        }
        var factor = BigDecimal.ONE.add(BigDecimal.valueOf(reps).divide(THIRTY, MathContext.DECIMAL64));
        return Optional.of(weightKg.multiply(factor).setScale(2, RoundingMode.HALF_UP));
    }
}
