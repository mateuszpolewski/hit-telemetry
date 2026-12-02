package dev.polewski.hittelemetry.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OneRepMaxEstimatorTest {

    @ParameterizedTest
    @CsvSource({
        "100, 10, 133.33",
        "140, 8, 177.33",
        "60, 12, 84.00",
        "82.5, 6, 99.00",
        "100, 30, 200.00"
    })
    void appliesEpleyFormula(BigDecimal weight, int reps, BigDecimal expected) {
        assertThat(OneRepMaxEstimator.epley(weight, reps)).hasValue(expected);
    }

    @Test
    void singleRepIsItsOwnMax() {
        assertThat(OneRepMaxEstimator.epley(new BigDecimal("150"), 1)).hasValue(new BigDecimal("150.00"));
    }

    @ParameterizedTest
    @CsvSource({"100, 0", "0, 10", "100, 31"})
    void isUndefinedForZeroWeightZeroRepsOrHighRepSets(BigDecimal weight, int reps) {
        assertThat(OneRepMaxEstimator.epley(weight, reps)).isEmpty();
    }
}
