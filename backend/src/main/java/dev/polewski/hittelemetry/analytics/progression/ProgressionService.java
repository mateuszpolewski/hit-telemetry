package dev.polewski.hittelemetry.analytics.progression;

import dev.polewski.hittelemetry.analytics.progression.ProgressionResponses.ExerciseProgression;
import dev.polewski.hittelemetry.analytics.progression.ProgressionResponses.ExerciseSummary;
import dev.polewski.hittelemetry.analytics.progression.ProgressionResponses.SessionPoint;
import dev.polewski.hittelemetry.analytics.progression.ProgressionResponses.TrendResponse;
import dev.polewski.hittelemetry.shared.error.ResourceNotFoundException;
import dev.polewski.hittelemetry.shared.security.CurrentUser;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ProgressionService {

    private final ProgressionQueries queries;

    ProgressionService(ProgressionQueries queries) {
        this.queries = queries;
    }

    /** Exercises with at least one logged session, most recently trained first, so inactive ones sink. */
    @Transactional(readOnly = true)
    List<ExerciseSummary> exercises(CurrentUser user) {
        var topSets = queries.topSets(user.id());
        var latestWorkout = topSets.stream().map(SessionTopSet::sessionDate).max(Comparator.naturalOrder())
                .orElse(LocalDate.MIN);
        var historyByExercise = topSets.stream().collect(Collectors.groupingBy(SessionTopSet::exerciseId));
        return queries.exercises(user.id()).stream()
                .filter(exercise -> historyByExercise.containsKey(exercise.id()))
                .map(exercise -> summarize(exercise, historyByExercise.get(exercise.id()), latestWorkout))
                .sorted(Comparator.comparing(ExerciseSummary::lastSessionDate).reversed()
                        .thenComparing(ExerciseSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    ExerciseProgression progression(CurrentUser user, UUID exerciseId) {
        var exercise = queries.exercise(user.id(), exerciseId)
                .orElseThrow(() -> new ResourceNotFoundException("Exercise", exerciseId));
        var latestWorkout = queries.latestSessionDate(user.id()).orElse(LocalDate.MIN);
        var progression = ProgressionAnalyzer.analyze(queries.topSets(user.id(), exerciseId), latestWorkout);
        return new ExerciseProgression(exercise.id(), exercise.name(), progression.bestE1rmKg(),
                TrendResponse.from(progression.trend()),
                progression.points().stream().map(SessionPoint::from).toList());
    }

    private static ExerciseSummary summarize(ProgressionQueries.Exercise exercise, List<SessionTopSet> history,
            LocalDate latestWorkout) {
        var progression = ProgressionAnalyzer.analyze(history, latestWorkout);
        var points = progression.points();
        var latestE1rm = points.reversed().stream()
                .map(point -> point.session().e1rmKg())
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        return new ExerciseSummary(exercise.id(), exercise.name(), points.size(),
                points.getFirst().session().sessionDate(), points.getLast().session().sessionDate(),
                latestE1rm, progression.bestE1rmKg(), TrendResponse.from(progression.trend()));
    }
}
