package dev.polewski.hittelemetry.analytics.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories.History;
import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories.OpenPlateau;
import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories.Session;
import dev.polewski.hittelemetry.analytics.review.YearReview.Gain;
import dev.polewski.hittelemetry.analytics.review.YearReview.Stalled;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class YearReviewCalculatorTest {

    private static final LocalDate START = LocalDate.of(2025, 11, 3);

    /**
     * Weekly sessions from {@link #START}: an e1RM, {@code "120*"} for a record, {@code "-"} for a session logged but
     * not performed, or null for a performed session without an e1RM.
     */
    private static History history(String name, @Nullable OpenPlateau plateau, @Nullable String... sessions) {
        var list = new ArrayList<Session>();
        for (var i = 0; i < sessions.length; i++) {
            var s = sessions[i];
            var performed = !"-".equals(s);
            var e1rm = s == null || !performed ? null : new BigDecimal(s.replace("*", ""));
            list.add(new Session(START.plusWeeks(i), e1rm, s != null && s.endsWith("*"), performed));
        }
        return new History(UUID.nameUUIDFromBytes(name.getBytes()), name, list, plateau);
    }

    private static YearReview review(int year, History... histories) {
        return YearReviewCalculator.review(year, List.of(histories), null).orElseThrow();
    }

    @Test
    void isEmptyForAYearWithoutPerformedWorkouts() {
        var history = history("Leg press", null, "100", "105*");

        assertThat(YearReviewCalculator.review(2027, List.of(history), null)).isEmpty();
    }

    @Test
    void countsWorkoutsRecordsAndThePreviousYear() {
        // Weeks 0-8 fall in 2025 (Nov 3 - Dec 29), weeks 9+ in 2026.
        var legPress = history("Leg press", null, "100", "105*", "-", "-", "-", "-", "-", "-", "-", "110*", "112*");
        var pullover = history("Pullover", null, "50", "-", "-", "-", "-", "-", "-", "-", "-", "55*", "54");

        var review = review(2026, legPress, pullover);

        assertThat(review.workouts()).isEqualTo(2);
        assertThat(review.previousYearWorkouts()).isEqualTo(2);
        assertThat(review.records()).isEqualTo(3);
        assertThat(review.workoutsWithRecord()).isEqualTo(2);
        assertThat(review.firstWorkout()).isEqualTo(START.plusWeeks(9));
        assertThat(review.startsAtFirstWorkout()).isFalse();
        assertThat(review(2025, legPress, pullover).startsAtFirstWorkout()).isTrue();
        assertThat(review(2025, legPress, pullover).previousYearWorkouts()).isNull();
    }

    @Test
    void ranksGainsWithinTheYearByIncreaseInKilograms() {
        var legPress = history("Leg press", null, "200", "220*");
        var curl = history("Curl", null, "30", "36*");
        var calf = history("Calf raise", null, "80", "80");
        var squat = history("Squat", null, "150");

        assertThat(review(2025, curl, calf, squat, legPress).gains()).containsExactly(
                new Gain(legPress.exerciseId(), "Leg press", new BigDecimal("200"), new BigDecimal("220")),
                new Gain(curl.exerciseId(), "Curl", new BigDecimal("30"), new BigDecimal("36")));
    }

    @Test
    void measuresGainsFromTheFirstRatedSessionOfTheYear() {
        var legPress = history("Leg press", null, "200", "-", "-", "-", "-", "-", "-", "-", "-", "100", "120*", "110");

        assertThat(review(2026, legPress).gains())
                .containsExactly(new Gain(legPress.exerciseId(), "Leg press", new BigDecimal("100"), new BigDecimal("120")));
    }

    @Test
    void countsPlateausBrokenInTheYearAndListsOpenOnes() {
        var legPress = history("Leg press", null, "100", "100", "100", "100", "101*", "100", "-", "-", "-", "100",
                "100", "100", "102*");
        var curl = history("Curl", new OpenPlateau(4, START), "30", "29", "29", "30", "30");

        var review = review(2026, legPress, curl);

        assertThat(review.plateaus().broken()).isEqualTo(1);
        assertThat(review.plateaus().open())
                .containsExactly(new Stalled(curl.exerciseId(), "Curl", 4, START));
    }
}
