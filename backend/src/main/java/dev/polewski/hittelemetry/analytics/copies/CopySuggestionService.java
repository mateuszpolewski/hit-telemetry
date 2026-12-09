package dev.polewski.hittelemetry.analytics.copies;

import dev.polewski.hittelemetry.analytics.copies.CopyRunDetector.LoggedSession;
import dev.polewski.hittelemetry.analytics.copies.CopyRunDetector.SetValue;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.CopySuggestion;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.DismissedRun;
import dev.polewski.hittelemetry.shared.error.ResourceNotFoundException;
import dev.polewski.hittelemetry.shared.security.CurrentUser;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Detects copy-paste runs across the user's exercises and records runs confirmed as real training. */
@Service
@EnableConfigurationProperties(CopySuggestionProperties.class)
class CopySuggestionService {

    private record Row(UUID exerciseId, String exerciseName, UUID sessionId, LocalDate date, SetValue set,
            boolean performed) {}

    private record Dismissal(UUID exerciseId, LocalDate originalDate) {}

    private final JdbcClient jdbc;
    private final CopySuggestionProperties properties;

    CopySuggestionService(JdbcClient jdbc, CopySuggestionProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /** Undismissed runs, longest first. */
    @Transactional(readOnly = true)
    List<CopySuggestion> suggestions(CurrentUser user) {
        var rows = jdbc.sql("""
                        SELECT s.exercise_id, e.display_name, s.session_id, ws.session_date, s.weight_kg, s.reps,
                               s.performed
                        FROM workout_sets s
                        JOIN workout_sessions ws ON ws.id = s.session_id AND ws.user_id = s.user_id
                        JOIN exercises e ON e.id = s.exercise_id AND e.user_id = s.user_id
                        WHERE s.user_id = :userId
                        ORDER BY s.exercise_id, ws.session_date, s.set_order, s.weight_kg DESC, s.reps DESC""")
                .param("userId", user.id())
                .query((rs, _) -> new Row(
                        rs.getObject("exercise_id", UUID.class),
                        rs.getString("display_name"),
                        rs.getObject("session_id", UUID.class),
                        rs.getObject("session_date", LocalDate.class),
                        new SetValue(rs.getBigDecimal("weight_kg"), rs.getInt("reps")),
                        rs.getBoolean("performed")))
                .list();
        var dismissedUntil = dismissals(user);

        var suggestions = new ArrayList<CopySuggestion>();
        for (var exercise : sessionsByExercise(rows).entrySet()) {
            var name = exercise.getValue().name();
            for (var run : CopyRunDetector.detect(exercise.getValue().sessions(), properties.minRun())) {
                var until = dismissedUntil.get(new Dismissal(exercise.getKey(), run.originalDate()));
                if (until == null || run.to().isAfter(until)) {
                    suggestions.add(new CopySuggestion(exercise.getKey(), name, run.originalDate(), run.from(),
                            run.to(), run.sessionCount(), run.sets()));
                }
            }
        }
        suggestions.sort(Comparator.comparingInt(CopySuggestion::sessionCount).reversed()
                .thenComparing(CopySuggestion::exerciseName));
        return suggestions;
    }

    /** Records the run as real; dismissing it again later keeps the furthest end date. */
    @Transactional
    void dismiss(CurrentUser user, UUID exerciseId, LocalDate originalDate, LocalDate to) {
        var exists = jdbc.sql("SELECT EXISTS (SELECT 1 FROM exercises WHERE id = :id AND user_id = :userId)")
                .param("id", exerciseId)
                .param("userId", user.id())
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw new ResourceNotFoundException("Exercise", exerciseId);
        }
        jdbc.sql("""
                        INSERT INTO copy_suggestion_dismissals (user_id, exercise_id, original_date, to_date)
                        VALUES (:userId, :exerciseId, :originalDate, :to)
                        ON CONFLICT (user_id, exercise_id, original_date)
                        DO UPDATE SET to_date = GREATEST(copy_suggestion_dismissals.to_date, EXCLUDED.to_date)""")
                .param("userId", user.id())
                .param("exerciseId", exerciseId)
                .param("originalDate", originalDate)
                .param("to", to)
                .update();
    }

    /** Runs confirmed as real, most recently confirmed first. */
    @Transactional(readOnly = true)
    List<DismissedRun> dismissedRuns(CurrentUser user) {
        return jdbc.sql("""
                        SELECT d.exercise_id, e.display_name, d.original_date, d.to_date
                        FROM copy_suggestion_dismissals d
                        JOIN exercises e ON e.id = d.exercise_id AND e.user_id = d.user_id
                        WHERE d.user_id = :userId
                        ORDER BY d.created_at DESC, e.display_name, d.original_date""")
                .param("userId", user.id())
                .query((rs, _) -> new DismissedRun(
                        rs.getObject("exercise_id", UUID.class),
                        rs.getString("display_name"),
                        rs.getObject("original_date", LocalDate.class),
                        rs.getObject("to_date", LocalDate.class)))
                .list();
    }

    /** Undoes a confirmation, so the run is suggested again while it is still a copy-paste candidate. */
    @Transactional
    void undoDismissal(CurrentUser user, UUID exerciseId, LocalDate originalDate) {
        var deleted = jdbc.sql("""
                        DELETE FROM copy_suggestion_dismissals
                        WHERE user_id = :userId AND exercise_id = :exerciseId AND original_date = :originalDate""")
                .param("userId", user.id())
                .param("exerciseId", exerciseId)
                .param("originalDate", originalDate)
                .update();
        if (deleted == 0) {
            throw new ResourceNotFoundException("Dismissal", exerciseId + "/" + originalDate);
        }
    }

    private Map<Dismissal, LocalDate> dismissals(CurrentUser user) {
        return jdbc.sql("SELECT exercise_id, original_date, to_date FROM copy_suggestion_dismissals WHERE user_id = :userId")
                .param("userId", user.id())
                .query((rs, _) -> Map.entry(
                        new Dismissal(rs.getObject("exercise_id", UUID.class),
                                rs.getObject("original_date", LocalDate.class)),
                        rs.getObject("to_date", LocalDate.class)))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private record ExerciseSessions(String name, List<LoggedSession> sessions) {}

    /** Folds set rows (ordered by exercise, date, set order) into each exercise's chronological sessions. */
    private static Map<UUID, ExerciseSessions> sessionsByExercise(List<Row> rows) {
        var result = new LinkedHashMap<UUID, ExerciseSessions>();
        var i = 0;
        while (i < rows.size()) {
            var first = rows.get(i);
            var sets = new ArrayList<SetValue>();
            var performed = false;
            while (i < rows.size() && rows.get(i).sessionId().equals(first.sessionId())
                    && rows.get(i).exerciseId().equals(first.exerciseId())) {
                sets.add(rows.get(i).set());
                performed |= rows.get(i).performed();
                i++;
            }
            result.computeIfAbsent(first.exerciseId(), _ -> new ExerciseSessions(first.exerciseName(), new ArrayList<>()))
                    .sessions()
                    .add(new LoggedSession(first.sessionId(), first.date(), List.copyOf(sets), performed));
        }
        return result;
    }
}
