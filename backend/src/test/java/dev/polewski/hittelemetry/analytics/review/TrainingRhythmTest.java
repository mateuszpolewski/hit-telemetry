package dev.polewski.hittelemetry.analytics.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.polewski.hittelemetry.analytics.review.TrainingRhythm.Phase;
import dev.polewski.hittelemetry.analytics.review.TrainingRhythm.Rest;
import dev.polewski.hittelemetry.analytics.review.TrainingRhythm.Week;
import java.time.LocalDate;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class TrainingRhythmTest {

    /** A Monday. */
    private static final LocalDate MON = LocalDate.of(2026, 1, 5);

    private static TreeSet<LocalDate> dates(LocalDate... dates) {
        return new TreeSet<>(Set.of(dates));
    }

    /** Workouts on the given weekday offsets (0 = Monday) in each of {@code weeks} weeks from {@code start}. */
    private static TreeSet<LocalDate> schedule(LocalDate start, int weeks, int... days) {
        var dates = new TreeSet<LocalDate>();
        for (var w = 0; w < weeks; w++) {
            for (var d : days) {
                dates.add(start.plusWeeks(w).plusDays(d));
            }
        }
        return dates;
    }

    @Test
    void countsWorkoutsAndRecordWorkoutsPerMondayWeek() {
        var rhythm = TrainingRhythm.analyze(2026, dates(MON, MON.plusDays(3), MON.plusDays(7), MON.plusDays(20)),
                Set.of(MON.plusDays(3)));

        assertThat(rhythm.weeks()).containsExactly(
                new Week(MON, 2, 1), new Week(MON.plusWeeks(1), 1, 0), new Week(MON.plusWeeks(2), 1, 0));
        assertThat(rhythm.weeksTrained()).isEqualTo(3);
        assertThat(rhythm.longestStreakWeeks()).isEqualTo(3);
    }

    @Test
    void tracksFromJanuaryFirstWhenTheAthleteTrainedBeforeTheYear() {
        var rhythm = TrainingRhythm.analyze(2026, dates(LocalDate.of(2025, 12, 29), MON.plusWeeks(1)), Set.of());

        assertThat(rhythm.weeks()).extracting(Week::start)
                .containsExactly(LocalDate.of(2025, 12, 29), MON, MON.plusWeeks(1));
        assertThat(rhythm.weeks()).extracting(Week::workouts).containsExactly(0, 0, 1);
        assertThat(rhythm.weeksTracked()).isEqualTo(3);
        assertThat(rhythm.rests()).containsExactly(new Rest(MON.plusWeeks(1), 14));
    }

    @Test
    void tracksFromTheFirstWorkoutWhenHistoryStartsInTheYear() {
        var rhythm = TrainingRhythm.analyze(2026, dates(MON.plusWeeks(8), MON.plusWeeks(9)), Set.of());

        assertThat(rhythm.weeks()).extracting(Week::start).containsExactly(MON.plusWeeks(8), MON.plusWeeks(9));
        assertThat(rhythm.rests()).containsExactly(new Rest(MON.plusWeeks(9), 7));
    }

    @Test
    void splitsTwiceWeeklyAndWeeklyTrainingIntoPhases() {
        var dates = schedule(MON, 12, 0, 3);
        dates.addAll(schedule(MON.plusWeeks(12), 12, 0));

        var phases = TrainingRhythm.analyze(2026, dates, Set.of(MON.plusDays(3), MON.plusWeeks(20))).phases();

        assertThat(phases).containsExactly(
                new Phase(MON, MON.plusWeeks(11).plusDays(3), 2, 24, 1, 3),
                new Phase(MON.plusWeeks(12), MON.plusWeeks(23), 1, 12, 1, 7));
    }

    @Test
    void aShortBreakNeitherStartsAPhaseNorSkewsTheTypicalRest() {
        var dates = schedule(MON, 10, 0);
        dates.addAll(schedule(MON.plusWeeks(12), 10, 0));

        var rhythm = TrainingRhythm.analyze(2026, dates, Set.of());

        assertThat(rhythm.phases()).containsExactly(new Phase(MON, MON.plusWeeks(21), 1, 20, 0, 7));
        assertThat(rhythm.rests()).filteredOn(r -> r.days() >= TrainingRhythm.BREAK_DAYS)
                .containsExactly(new Rest(MON.plusWeeks(12), 21));
        assertThat(rhythm.weeksTrained()).isEqualTo(20);
        assertThat(rhythm.weeksTracked()).isEqualTo(22);
        assertThat(rhythm.longestStreakWeeks()).isEqualTo(10);
    }

    @Test
    void aSingleExtraWorkoutDoesNotStartAPhase() {
        var dates = schedule(MON, 12, 0);
        dates.add(MON.plusWeeks(5).plusDays(3));

        assertThat(TrainingRhythm.analyze(2026, dates, Set.of()).phases()).extracting(Phase::perWeek)
                .containsExactly(1);
    }

    @Test
    void rejectsAYearWithoutWorkouts() {
        assertThatIllegalArgumentException().isThrownBy(() -> TrainingRhythm.analyze(2025, dates(MON), Set.of()));
    }
}
