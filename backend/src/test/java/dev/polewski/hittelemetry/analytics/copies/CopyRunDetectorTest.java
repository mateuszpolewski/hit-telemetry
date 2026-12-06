package dev.polewski.hittelemetry.analytics.copies;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.analytics.copies.CopyRunDetector.CopyRun;
import dev.polewski.hittelemetry.analytics.copies.CopyRunDetector.LoggedSession;
import dev.polewski.hittelemetry.analytics.copies.CopyRunDetector.SetValue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CopyRunDetectorTest {

    private static final LocalDate START = LocalDate.of(2026, 5, 9);

    /**
     * One session per week. Each entry is the session's sets, e.g. {@code "80x7"} or {@code "80x7 40x3"} with a
     * drop set; a leading {@code !} marks a session excluded as not performed.
     */
    private static List<LoggedSession> weekly(String... sessions) {
        var result = new ArrayList<LoggedSession>();
        for (var i = 0; i < sessions.length; i++) {
            var performed = !sessions[i].startsWith("!");
            var sets = new ArrayList<SetValue>();
            for (var set : sessions[i].replace("!", "").split(" ")) {
                var parts = set.split("x");
                sets.add(new SetValue(new BigDecimal(parts[0]), Integer.parseInt(parts[1])));
            }
            result.add(new LoggedSession(UUID.randomUUID(), START.plusWeeks(i), sets, performed));
        }
        return result;
    }

    private static String[] repeat(String session, int times) {
        var result = new String[times];
        Arrays.fill(result, session);
        return result;
    }

    private static String[] concat(String[]... parts) {
        return Arrays.stream(parts).flatMap(Arrays::stream).toArray(String[]::new);
    }

    @Test
    void suggestsEverySessionAfterTheOriginalOfALongIdenticalRun() {
        var runs = CopyRunDetector.detect(weekly(concat(new String[] {"75x8"}, repeat("80x7", 10))), 10);

        assertThat(runs).containsExactly(new CopyRun(START.plusWeeks(1),
                List.of(new SetValue(new BigDecimal("80"), 7)), START.plusWeeks(2), START.plusWeeks(10), 9));
    }

    @Test
    void ignoresRunsShorterThanTheThresholdBecauseRepeatingASetIsNormal() {
        assertThat(CopyRunDetector.detect(weekly(repeat("80x7", 9)), 10)).isEmpty();
    }

    @Test
    void comparesDropSetsToo() {
        var sessions = repeat("30x7 15x5", 10);
        sessions[5] = "30x7 15x4";

        assertThat(CopyRunDetector.detect(weekly(sessions), 5)).hasSize(1)
                .first().satisfies(run -> assertThat(run.originalDate()).isEqualTo(START));
        assertThat(CopyRunDetector.detect(weekly(sessions), 6)).isEmpty();
    }

    @Test
    void treatsTheSameWeightAtDifferentScalesAsEqual() {
        var sessions = weekly("80x7", "80.00x7", "80.0x7");

        assertThat(CopyRunDetector.detect(sessions, 3)).hasSize(1);
        assertThat(new SetValue(new BigDecimal("80.00"), 7).weightKg().toString()).isEqualTo("80");
        assertThat(new SetValue(new BigDecimal("17.50"), 7).weightKg().toString()).isEqualTo("17.5");
    }

    @Test
    void spansAlreadyExcludedCopiesButSuggestsOnlyThoseStillCounted() {
        var sessions = repeat("80x7", 12);
        sessions[1] = "!80x7";
        sessions[2] = "!80x7";
        sessions[11] = "!80x7";

        var run = CopyRunDetector.detect(weekly(sessions), 10).getFirst();

        assertThat(run.originalDate()).isEqualTo(START);
        assertThat(run.from()).isEqualTo(START.plusWeeks(3));
        assertThat(run.to()).isEqualTo(START.plusWeeks(10));
        assertThat(run.sessionCount()).isEqualTo(8);
    }

    @Test
    void dropsARunWhoseCopiesAreAllExcluded() {
        var sessions = repeat("!80x7", 10);
        sessions[0] = "80x7";

        assertThat(CopyRunDetector.detect(weekly(sessions), 10)).isEmpty();
    }

    @Test
    void findsSeveralRunsOfOneExercise() {
        var runs = CopyRunDetector.detect(weekly(concat(repeat("70x7", 4), new String[] {"72x7"}, repeat("80x7", 3))), 3);

        assertThat(runs).extracting(CopyRun::originalDate).containsExactly(START, START.plusWeeks(5));
        assertThat(runs).extracting(CopyRun::sessionCount).containsExactly(3, 2);
    }
}
