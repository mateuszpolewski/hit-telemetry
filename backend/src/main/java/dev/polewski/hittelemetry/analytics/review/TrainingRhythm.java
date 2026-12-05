package dev.polewski.hittelemetry.analytics.review;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * How regularly the athlete trained in one year, measured per week rather than per day: HIT is low-frequency,
 * often one or two workouts a week, so a missed day means nothing while a missed week does.
 *
 * <p>Weeks run Monday to Sunday. Tracking starts on January 1 if the athlete trained before the year, otherwise
 * at their first workout, and ends at the last workout of the year. Frequency phases come from a 4-week window
 * centred on each week; phases shorter than {@value #MIN_PHASE_WEEKS} weeks are folded into a neighbour so a
 * single busy or missed week does not start a new phase.
 */
final class TrainingRhythm {

    /** A rest at least this long is a break: shown on its own and left out of the typical rest. */
    static final int BREAK_DAYS = 14;
    static final int MIN_PHASE_WEEKS = 4;

    private TrainingRhythm() {}

    record Week(LocalDate start, int workouts, int recordWorkouts) {}

    record Rest(LocalDate date, int days) {}

    record Phase(LocalDate from, LocalDate to, int perWeek, int workouts, int recordWorkouts,
            @Nullable Integer typicalRestDays) {}

    record Rhythm(int weeksTrained, int weeksTracked, int longestStreakWeeks, List<Week> weeks, List<Rest> rests,
            List<Phase> phases) {}

    /**
     * @param workoutDates every workout up to the end of {@code year}, earlier years included, so the first rest of
     *     the year and the start of tracking are known; must contain at least one date in {@code year}
     * @param recordDates workouts in which at least one exercise set a personal record
     */
    static Rhythm analyze(int year, NavigableSet<LocalDate> workoutDates, Set<LocalDate> recordDates) {
        var jan1 = LocalDate.of(year, 1, 1);
        var inYear = new TreeSet<>(workoutDates.subSet(jan1, true, LocalDate.of(year, 12, 31), true));
        if (inYear.isEmpty()) {
            throw new IllegalArgumentException("No workouts in " + year);
        }
        var trackedFrom = workoutDates.first().isBefore(jan1) ? jan1 : inYear.first();

        var weeks = new ArrayList<Week>();
        for (var start = monday(trackedFrom); !start.isAfter(inYear.last()); start = start.plusWeeks(1)) {
            var days = inYear.subSet(start, true, start.plusDays(6), true);
            weeks.add(new Week(start, days.size(), (int) days.stream().filter(recordDates::contains).count()));
        }

        var rests = new ArrayList<Rest>();
        for (var date : inYear) {
            var previous = workoutDates.lower(date);
            if (previous != null) {
                rests.add(new Rest(date, (int) ChronoUnit.DAYS.between(previous, date)));
            }
        }

        var streak = 0;
        var longest = 0;
        for (var week : weeks) {
            streak = week.workouts() > 0 ? streak + 1 : 0;
            longest = Math.max(longest, streak);
        }
        var trained = (int) weeks.stream().filter(w -> w.workouts() > 0).count();
        return new Rhythm(trained, weeks.size(), longest, List.copyOf(weeks), List.copyOf(rests),
                phases(weeks, rests, inYear, recordDates));
    }

    private static LocalDate monday(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** A run of consecutive weeks, by index into the week list. */
    private record Run(int from, int to, int perWeek) {
        int length() {
            return to - from + 1;
        }
    }

    private static List<Phase> phases(List<Week> weeks, List<Rest> rests, NavigableSet<LocalDate> inYear,
            Set<LocalDate> recordDates) {
        var runs = new ArrayList<Run>();
        for (var i = 0; i < weeks.size(); i++) {
            var from = Math.max(0, i - 1);
            var to = Math.min(weeks.size() - 1, i + 2);
            var workouts = weeks.subList(from, to + 1).stream().mapToInt(Week::workouts).sum();
            var perWeek = Math.max(1, roundHalfUp(workouts, to - from + 1));
            if (!runs.isEmpty() && runs.getLast().perWeek() == perWeek) {
                runs.set(runs.size() - 1, new Run(runs.getLast().from(), i, perWeek));
            } else {
                runs.add(new Run(i, i, perWeek));
            }
        }
        foldShortRuns(runs);

        var phases = new ArrayList<Phase>();
        for (var run : runs) {
            var start = weeks.get(run.from()).start();
            var days = inYear.subSet(start, true, weeks.get(run.to()).start().plusDays(6), true);
            if (days.isEmpty()) {
                continue;
            }
            var perWeek = Math.max(1, roundHalfUp(days.size(), run.length()));
            var restDays = rests.stream()
                    .filter(r -> days.contains(r.date()) && r.days() < BREAK_DAYS)
                    .map(Rest::days)
                    .sorted()
                    .toList();
            var phase = new Phase(days.first(), days.last(), perWeek, days.size(),
                    (int) days.stream().filter(recordDates::contains).count(), median(restDays));
            if (!phases.isEmpty() && phases.getLast().perWeek() == perWeek) {
                phase = merge(phases.removeLast(), phase, rests);
            }
            phases.add(phase);
        }
        return List.copyOf(phases);
    }

    /** Folds the shortest run under {@link #MIN_PHASE_WEEKS} into its predecessor (or successor) until none is left. */
    private static void foldShortRuns(List<Run> runs) {
        while (runs.size() > 1) {
            var shortest = -1;
            for (var i = 0; i < runs.size(); i++) {
                if (runs.get(i).length() < MIN_PHASE_WEEKS
                        && (shortest < 0 || runs.get(i).length() < runs.get(shortest).length())) {
                    shortest = i;
                }
            }
            if (shortest < 0) {
                return;
            }
            var neighbour = shortest == 0 ? 1 : shortest - 1;
            var a = runs.get(Math.min(shortest, neighbour));
            var b = runs.get(Math.max(shortest, neighbour));
            var merged = new Run(a.from(), b.to(), runs.get(neighbour).perWeek());
            runs.remove(Math.max(shortest, neighbour));
            runs.set(Math.min(shortest, neighbour), merged);
            for (var i = runs.size() - 1; i > 0; i--) {
                if (runs.get(i).perWeek() == runs.get(i - 1).perWeek()) {
                    runs.set(i - 1, new Run(runs.get(i - 1).from(), runs.get(i).to(), runs.get(i).perWeek()));
                    runs.remove(i);
                }
            }
        }
    }

    /** Two adjacent phases with the same frequency, split only by weeks without workouts, become one. */
    private static Phase merge(Phase a, Phase b, List<Rest> rests) {
        var restDays = rests.stream()
                .filter(r -> !r.date().isBefore(a.from()) && !r.date().isAfter(b.to()) && r.days() < BREAK_DAYS)
                .map(Rest::days)
                .sorted()
                .toList();
        return new Phase(a.from(), b.to(), a.perWeek(), a.workouts() + b.workouts(),
                a.recordWorkouts() + b.recordWorkouts(), median(restDays));
    }

    private static @Nullable Integer median(List<Integer> sorted) {
        if (sorted.isEmpty()) {
            return null;
        }
        var middle = sorted.size() / 2;
        return sorted.size() % 2 == 1
                ? sorted.get(middle)
                : roundHalfUp(sorted.get(middle - 1) + sorted.get(middle), 2);
    }

    private static int roundHalfUp(int numerator, int denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), 0, RoundingMode.HALF_UP)
                .intValueExact();
    }
}
