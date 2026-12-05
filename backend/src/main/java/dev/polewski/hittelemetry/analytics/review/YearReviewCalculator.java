package dev.polewski.hittelemetry.analytics.review;

import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories;
import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories.History;
import dev.polewski.hittelemetry.analytics.progression.ExerciseHistories.Session;
import dev.polewski.hittelemetry.analytics.review.YearReview.Gain;
import dev.polewski.hittelemetry.analytics.review.YearReview.Plateaus;
import dev.polewski.hittelemetry.analytics.review.YearReview.Stalled;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** Builds a {@link YearReview} from exercise histories cut off at the end of the year. */
final class YearReviewCalculator {

    static final int MAX_GAINS = 5;

    private YearReviewCalculator() {}

    /** Empty when the athlete has no performed workout in {@code year}. */
    static Optional<YearReview> review(int year, List<History> histories, @Nullable Integer tutSeconds) {
        var sessions = histories.stream().flatMap(h -> h.sessions().stream()).toList();
        var workoutDates = sessions.stream().filter(Session::performed).map(Session::date)
                .collect(Collectors.toCollection(TreeSet::new));
        var inYear = workoutDates.stream().filter(d -> d.getYear() == year).toList();
        if (inYear.isEmpty()) {
            return Optional.empty();
        }
        var recordDates = sessions.stream().filter(Session::personalRecord).map(Session::date)
                .collect(Collectors.toSet());
        var previousYear = (int) workoutDates.stream().filter(d -> d.getYear() == year - 1).count();

        return Optional.of(new YearReview(
                year,
                inYear.getFirst(),
                inYear.getLast(),
                workoutDates.first().getYear() == year,
                inYear.size(),
                previousYear > 0 ? previousYear : null,
                (int) sessions.stream().filter(s -> s.personalRecord() && s.date().getYear() == year).count(),
                (int) inYear.stream().filter(recordDates::contains).count(),
                TrainingRhythm.analyze(year, workoutDates, recordDates),
                gains(year, histories),
                new Plateaus(
                        histories.stream().mapToInt(h -> plateausBroken(year, h)).sum(),
                        histories.stream()
                                .<Stalled>mapMulti((h, open) -> {
                                    if (h.plateau() instanceof ExerciseHistories.OpenPlateau p) {
                                        open.accept(new Stalled(h.exerciseId(), h.name(), p.sessionsSinceRecord(),
                                                p.lastRecordDate()));
                                    }
                                })
                                .sorted(Comparator.comparingInt(Stalled::sessionsSinceRecord).reversed()
                                        .thenComparing(Stalled::name, String.CASE_INSENSITIVE_ORDER))
                                .toList()),
                tutSeconds));
    }

    /**
     * Exercises with the largest e1RM gain in kilograms over the year, from their first rated session in it. Absolute
     * rather than relative, so a light exercise's large percentage does not outrank real strength gains.
     */
    private static List<Gain> gains(int year, List<History> histories) {
        return histories.stream()
                .map(h -> gain(year, h))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(YearReviewCalculator::increase).reversed()
                        .thenComparing(Gain::name, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_GAINS)
                .toList();
    }

    private static @Nullable Gain gain(int year, History history) {
        var rated = history.sessions().stream()
                .filter(s -> s.date().getYear() == year)
                .map(Session::e1rmKg)
                .filter(Objects::nonNull)
                .toList();
        if (rated.size() < 2) {
            return null;
        }
        var best = rated.stream().max(Comparator.naturalOrder()).orElseThrow();
        return best.compareTo(rated.getFirst()) > 0 && rated.getFirst().signum() > 0
                ? new Gain(history.exerciseId(), history.name(), rated.getFirst(), best)
                : null;
    }

    private static BigDecimal increase(Gain gain) {
        return gain.bestE1rmKg().subtract(gain.firstE1rmKg());
    }

    /** Records in {@code year} that came after at least {@link ExerciseHistories#PLATEAU_SESSIONS} sessions without one. */
    private static int plateausBroken(int year, History history) {
        var broken = 0;
        var sinceRecord = 0;
        var rated = false;
        for (var session : history.sessions()) {
            if (session.e1rmKg() == null) {
                continue;
            }
            if (!rated || session.personalRecord()) {
                if (session.personalRecord() && sinceRecord >= ExerciseHistories.PLATEAU_SESSIONS
                        && session.date().getYear() == year) {
                    broken++;
                }
                rated = true;
                sinceRecord = 0;
            } else {
                sinceRecord++;
            }
        }
        return broken;
    }
}
