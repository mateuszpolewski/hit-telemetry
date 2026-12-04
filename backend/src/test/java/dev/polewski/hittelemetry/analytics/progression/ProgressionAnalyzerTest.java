package dev.polewski.hittelemetry.analytics.progression;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ProgressionAnalyzerTest {

    private static final UUID EXERCISE = UUID.randomUUID();
    private static final LocalDate START = LocalDate.of(2026, 3, 3);

    /**
     * One session per week with the given top-set e1RMs ({@code null} = not rated). A trailing {@code !}
     * marks a session logged but not performed, e.g. {@code "120!"}.
     */
    private static List<SessionTopSet> weekly(@Nullable String... e1rms) {
        var sessions = new ArrayList<SessionTopSet>();
        for (var i = 0; i < e1rms.length; i++) {
            var value = e1rms[i];
            var performed = value == null || !value.endsWith("!");
            var e1rm = value == null ? null : new BigDecimal(value.replace("!", ""));
            sessions.add(new SessionTopSet(EXERCISE, UUID.randomUUID(), START.plusWeeks(i), new BigDecimal("100"),
                    8, 90, e1rm, performed));
        }
        return sessions;
    }

    private static List<Boolean> records(ProgressionAnalyzer.Progression progression) {
        return progression.points().stream().map(ProgressionAnalyzer.Point::personalRecord).toList();
    }

    @Test
    void marksSessionsThatBeatEveryEarlierE1rmAsRecords() {
        var progression = ProgressionAnalyzer.analyze(weekly("100", "105", "103", "105", "110"));

        assertThat(records(progression)).containsExactly(false, true, false, false, true);
        assertThat(progression.bestE1rmKg()).isEqualByComparingTo("110");
        assertThat(progression.trend()).isEqualTo(new Trend.Progressing(0, START.plusWeeks(4)));
    }

    @Test
    void reportsPlateauAfterThreeSessionsWithoutRecord() {
        var progression = ProgressionAnalyzer.analyze(weekly("100", "110", "108", "110", "109"));

        assertThat(progression.trend()).isEqualTo(new Trend.Plateau(3, START.plusWeeks(1)));
    }

    @Test
    void twoSessionsWithoutRecordIsStillProgressing() {
        var progression = ProgressionAnalyzer.analyze(weekly("100", "110", "108", "109"));

        assertThat(progression.trend()).isEqualTo(new Trend.Progressing(2, START.plusWeeks(1)));
    }

    @Test
    void needsTwoRatedSessionsForATrend() {
        assertThat(ProgressionAnalyzer.analyze(List.of()).trend()).isEqualTo(new Trend.InsufficientData(0));
        assertThat(ProgressionAnalyzer.analyze(weekly("100", null)).trend()).isEqualTo(new Trend.InsufficientData(1));
    }

    @Test
    void unratedSessionsAreShownButNeitherBreakNorExtendAPlateau() {
        var progression = ProgressionAnalyzer.analyze(weekly("100", "110", null, "105", null, "108", "109"));

        assertThat(progression.points()).hasSize(7);
        assertThat(progression.trend()).isEqualTo(new Trend.Plateau(3, START.plusWeeks(1)));
    }

    @Test
    void sortsSessionsChronologically() {
        var sessions = new ArrayList<>(weekly("100", "105"));
        sessions.addFirst(sessions.removeLast());

        var progression = ProgressionAnalyzer.analyze(sessions);

        assertThat(progression.points()).extracting(point -> point.session().sessionDate())
                .containsExactly(START, START.plusWeeks(1));
        assertThat(records(progression)).containsExactly(false, true);
    }

    @Test
    void equallingTheRecordIsNotANewRecord() {
        var progression = ProgressionAnalyzer.analyze(weekly("100", "100.00"));

        assertThat(records(progression)).containsExactly(false, false);
        assertThat(progression.trend()).isEqualTo(new Trend.Progressing(1, START));
    }

    @Test
    void sessionsNotPerformedAreShownButNeverRated() {
        var progression = ProgressionAnalyzer.analyze(weekly("100", "110", "120!", "108", "125!", "109"));

        assertThat(progression.points()).hasSize(6);
        assertThat(records(progression)).containsExactly(false, true, false, false, false, false);
        assertThat(progression.bestE1rmKg()).isEqualByComparingTo("110");
        assertThat(progression.trend()).isEqualTo(new Trend.Progressing(2, START.plusWeeks(1)));
    }

    @Test
    void copyingAnExerciseForwardWithoutDoingItDoesNotKeepItActive() {
        // Last really done in week 2, then copied forward for eight weeks while other exercises went on.
        var sessions = weekly("100", "105", "110", "110!", "110!", "110!", "110!", "110!", "110!", "110!", "110!");

        assertThat(ProgressionAnalyzer.analyze(sessions, START.plusWeeks(10)).trend())
                .isEqualTo(new Trend.Inactive(0, START.plusWeeks(2)));
    }

    @Test
    void exerciseNotTrainedForSixWeeksBeforeTheLatestWorkoutIsInactive() {
        var sessions = weekly("100", "110", "108");
        var lastSession = START.plusWeeks(2);

        assertThat(ProgressionAnalyzer.analyze(sessions, lastSession.plusDays(42)).trend())
                .isEqualTo(new Trend.Progressing(1, START.plusWeeks(1)));
        assertThat(ProgressionAnalyzer.analyze(sessions, lastSession.plusDays(43)).trend())
                .isEqualTo(new Trend.Inactive(1, START.plusWeeks(1)));
    }

    @Test
    void inactivityOverridesPlateauAndInsufficientData() {
        var latestWorkout = START.plusYears(1);

        assertThat(ProgressionAnalyzer.analyze(weekly("100", "110", "108", "110", "109"), latestWorkout).trend())
                .isEqualTo(new Trend.Inactive(3, START.plusWeeks(1)));
        assertThat(ProgressionAnalyzer.analyze(weekly("100"), latestWorkout).trend())
                .isEqualTo(new Trend.Inactive(0, START));
        assertThat(ProgressionAnalyzer.analyze(weekly((String) null), latestWorkout).trend())
                .isEqualTo(new Trend.Inactive(0, null));
    }
}
