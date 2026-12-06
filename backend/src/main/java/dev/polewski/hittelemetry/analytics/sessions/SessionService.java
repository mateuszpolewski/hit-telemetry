package dev.polewski.hittelemetry.analytics.sessions;

import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.PerformedRangeResult;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.SessionDetail;
import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.SetDetail;
import dev.polewski.hittelemetry.shared.error.ResourceNotFoundException;
import dev.polewski.hittelemetry.shared.security.CurrentUser;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and edits sessions. Every statement filters on {@code user_id}, so another tenant's id behaves
 * exactly like a missing one. Edits never touch {@code row_hash}: re-importing the original CSV row is
 * still recognised as a duplicate and does not overwrite the edit.
 */
@Service
class SessionService {

    private static final String SET_COLUMNS = """
            s.id, s.exercise_id, e.display_name, s.weight_kg, s.reps, s.tut_seconds, s.e1rm_kg,
            s.reached_failure, s.set_order, s.notes, s.performed""";

    private final JdbcClient jdbc;

    SessionService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    SessionDetail get(CurrentUser user, UUID sessionId) {
        record Header(LocalDate date, @Nullable String notes) {}
        var header = jdbc.sql("SELECT session_date, notes FROM workout_sessions WHERE id = :id AND user_id = :userId")
                .param("id", sessionId)
                .param("userId", user.id())
                .query((rs, _) -> new Header(rs.getObject("session_date", LocalDate.class), rs.getString("notes")))
                .optional()
                .orElseThrow(() -> new ResourceNotFoundException("Session", sessionId));
        var sets = jdbc.sql("""
                        SELECT %s
                        FROM workout_sets s
                        JOIN exercises e ON e.id = s.exercise_id AND e.user_id = s.user_id
                        WHERE s.session_id = :sessionId AND s.user_id = :userId
                        ORDER BY e.display_name, s.set_order""".formatted(SET_COLUMNS))
                .param("sessionId", sessionId)
                .param("userId", user.id())
                .query((rs, _) -> setDetail(rs))
                .list();
        return new SessionDetail(sessionId, header.date(), header.notes(), sets);
    }

    @Transactional
    SessionDetail updateNotes(CurrentUser user, UUID sessionId, @Nullable String notes) {
        var updated = jdbc.sql("UPDATE workout_sessions SET notes = :notes WHERE id = :id AND user_id = :userId")
                .param("notes", notes, Types.VARCHAR)
                .param("id", sessionId)
                .param("userId", user.id())
                .update();
        if (updated == 0) {
            throw new ResourceNotFoundException("Session", sessionId);
        }
        return get(user, sessionId);
    }

    @Transactional
    SetDetail updateTut(CurrentUser user, UUID setId, @Nullable Integer tutSeconds) {
        return updateSet(user, setId, "tut_seconds = :value", tutSeconds, Types.INTEGER);
    }

    @Transactional
    SetDetail updatePerformed(CurrentUser user, UUID setId, boolean performed) {
        return updateSet(user, setId, "performed = :value", performed, Types.BOOLEAN);
    }

    @Transactional
    PerformedRangeResult updatePerformedInRange(
            CurrentUser user, UUID exerciseId, LocalDate from, LocalDate to, boolean performed) {
        var exists = jdbc.sql("SELECT EXISTS (SELECT 1 FROM exercises WHERE id = :id AND user_id = :userId)")
                .param("id", exerciseId)
                .param("userId", user.id())
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw new ResourceNotFoundException("Exercise", exerciseId);
        }
        var sessionIds = jdbc.sql("""
                        UPDATE workout_sets s SET performed = :performed
                        FROM workout_sessions ws
                        WHERE s.user_id = :userId AND s.exercise_id = :exerciseId AND s.performed <> :performed
                          AND ws.id = s.session_id AND ws.user_id = s.user_id
                          AND ws.session_date BETWEEN :from AND :to
                        RETURNING s.session_id""")
                .param("performed", performed)
                .param("userId", user.id())
                .param("exerciseId", exerciseId)
                .param("from", from)
                .param("to", to)
                .query(UUID.class)
                .list();
        return new PerformedRangeResult(sessionIds.size(), (int) sessionIds.stream().distinct().count());
    }

    private SetDetail updateSet(CurrentUser user, UUID setId, String assignment, @Nullable Object value, int sqlType) {
        return jdbc.sql("""
                        UPDATE workout_sets s SET %s
                        FROM exercises e
                        WHERE s.id = :id AND s.user_id = :userId AND e.id = s.exercise_id AND e.user_id = s.user_id
                        RETURNING %s""".formatted(assignment, SET_COLUMNS))
                .param("value", value, sqlType)
                .param("id", setId)
                .param("userId", user.id())
                .query((rs, _) -> setDetail(rs))
                .optional()
                .orElseThrow(() -> new ResourceNotFoundException("Set", setId));
    }

    private static SetDetail setDetail(ResultSet rs) throws SQLException {
        return new SetDetail(
                rs.getObject("id", UUID.class),
                rs.getObject("exercise_id", UUID.class),
                rs.getString("display_name"),
                rs.getBigDecimal("weight_kg"),
                rs.getInt("reps"),
                rs.getObject("tut_seconds", Integer.class),
                rs.getObject("e1rm_kg", BigDecimal.class),
                rs.getBoolean("reached_failure"),
                rs.getInt("set_order"),
                rs.getString("notes"),
                rs.getBoolean("performed"));
    }
}
