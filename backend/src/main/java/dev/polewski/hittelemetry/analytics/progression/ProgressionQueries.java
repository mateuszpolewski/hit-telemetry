package dev.polewski.hittelemetry.analytics.progression;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Read-side queries; every statement is scoped to the requesting tenant. */
@Component
class ProgressionQueries {

    record Exercise(UUID id, String name) {}

    /** Picks each session's top set with DISTINCT ON, then orders the history chronologically. */
    private static final String TOP_SETS = """
            SELECT * FROM (
                SELECT DISTINCT ON (s.exercise_id, s.session_id)
                       s.exercise_id, s.session_id, ws.session_date, s.weight_kg, s.reps, s.tut_seconds, s.e1rm_kg,
                       s.performed
                FROM workout_sets s
                JOIN workout_sessions ws ON ws.id = s.session_id AND ws.user_id = s.user_id
                WHERE s.user_id = :userId %s
                ORDER BY s.exercise_id, s.session_id, s.performed DESC, s.e1rm_kg DESC NULLS LAST, s.weight_kg DESC,
                         s.reps DESC
            ) top
            ORDER BY exercise_id, session_date""";

    private final JdbcClient jdbc;

    ProgressionQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Exercise> exercises(UUID userId) {
        return jdbc.sql("SELECT id, display_name FROM exercises WHERE user_id = :userId")
                .param("userId", userId)
                .query((rs, _) -> new Exercise(rs.getObject("id", UUID.class), rs.getString("display_name")))
                .list();
    }

    Optional<Exercise> exercise(UUID userId, UUID exerciseId) {
        return jdbc.sql("SELECT id, display_name FROM exercises WHERE user_id = :userId AND id = :exerciseId")
                .param("userId", userId)
                .param("exerciseId", exerciseId)
                .query((rs, _) -> new Exercise(rs.getObject("id", UUID.class), rs.getString("display_name")))
                .optional();
    }

    /** Date of the user's most recent workout with at least one performed set, across all exercises. */
    Optional<LocalDate> latestSessionDate(UUID userId) {
        return jdbc.sql("""
                        SELECT ws.session_date FROM workout_sessions ws
                        WHERE ws.user_id = :userId
                          AND EXISTS (SELECT 1 FROM workout_sets s
                                      WHERE s.session_id = ws.id AND s.user_id = ws.user_id AND s.performed)
                        ORDER BY ws.session_date DESC LIMIT 1""")
                .param("userId", userId)
                .query(LocalDate.class)
                .optional();
    }

    List<SessionTopSet> topSets(UUID userId) {
        return jdbc.sql(TOP_SETS.formatted(""))
                .param("userId", userId)
                .query((rs, _) -> topSet(rs))
                .list();
    }

    List<SessionTopSet> topSets(UUID userId, UUID exerciseId) {
        return jdbc.sql(TOP_SETS.formatted("AND s.exercise_id = :exerciseId"))
                .param("userId", userId)
                .param("exerciseId", exerciseId)
                .query((rs, _) -> topSet(rs))
                .list();
    }

    private static SessionTopSet topSet(ResultSet rs) throws SQLException {
        return new SessionTopSet(
                rs.getObject("exercise_id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("session_date", LocalDate.class),
                rs.getBigDecimal("weight_kg"),
                rs.getInt("reps"),
                rs.getObject("tut_seconds", Integer.class),
                rs.getObject("e1rm_kg", BigDecimal.class),
                rs.getBoolean("performed"));
    }
}
