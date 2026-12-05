package dev.polewski.hittelemetry.analytics.progression;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only view of every exercise's analyzed history, for analytics features outside this package. Records and
 * plateaus come from the same {@link ProgressionAnalyzer} rules as the progress dashboard, so the numbers agree.
 */
@Component
public class ExerciseHistories {

    /** Consecutive rated sessions without a record that make a plateau. */
    public static final int PLATEAU_SESSIONS = ProgressionAnalyzer.PLATEAU_SESSIONS;

    /**
     * One exercise in one session. {@code e1rmKg} is null when the session is not rated (logged but not performed,
     * or no e1RM for the top set); a {@code personalRecord} beats every earlier rated session of the exercise.
     */
    public record Session(LocalDate date, @Nullable BigDecimal e1rmKg, boolean personalRecord, boolean performed) {}

    /** An open plateau: {@code sessionsSinceRecord} rated sessions since the record set on {@code lastRecordDate}. */
    public record OpenPlateau(int sessionsSinceRecord, LocalDate lastRecordDate) {}

    /** Sessions in chronological order; {@code plateau} is set when the exercise is on a plateau at the cut-off. */
    public record History(UUID exerciseId, String name, List<Session> sessions, @Nullable OpenPlateau plateau) {}

    private final ProgressionQueries queries;

    ExerciseHistories(ProgressionQueries queries) {
        this.queries = queries;
    }

    /**
     * Each exercise's history up to and including {@code until}, analyzed as if nothing after it had happened yet:
     * the plateau and inactivity rules measure from the latest workout on or before that day.
     */
    @Transactional(readOnly = true)
    public List<History> until(UUID userId, LocalDate until) {
        var topSets = queries.topSets(userId).stream().filter(s -> !s.sessionDate().isAfter(until)).toList();
        var latestWorkout = ProgressionAnalyzer.lastPerformed(topSets).orElse(LocalDate.MIN);
        var byExercise = topSets.stream().collect(Collectors.groupingBy(SessionTopSet::exerciseId));
        return queries.exercises(userId).stream()
                .filter(exercise -> byExercise.containsKey(exercise.id()))
                .map(exercise -> history(exercise, byExercise.get(exercise.id()), latestWorkout))
                .toList();
    }

    private static History history(ProgressionQueries.Exercise exercise, List<SessionTopSet> topSets,
            LocalDate latestWorkout) {
        var progression = ProgressionAnalyzer.analyze(topSets, latestWorkout);
        var sessions = progression.points().stream()
                .map(p -> new Session(p.session().sessionDate(), p.session().ratedE1rmKg(), p.personalRecord(),
                        p.session().performed()))
                .toList();
        var plateau = progression.trend() instanceof Trend.Plateau(var since, var lastRecord)
                ? new OpenPlateau(since, lastRecord)
                : null;
        return new History(exercise.id(), exercise.name(), sessions, plateau);
    }
}
