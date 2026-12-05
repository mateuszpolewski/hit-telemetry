package dev.polewski.hittelemetry.analytics.review;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Read-side queries; every statement is scoped to the requesting tenant and counts performed sets only. */
@Component
class YearReviewQueries {

    private final JdbcClient jdbc;

    YearReviewQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Calendar years with at least one performed workout, most recent first. */
    List<Integer> years(UUID userId) {
        return jdbc.sql("""
                        SELECT DISTINCT EXTRACT(YEAR FROM ws.session_date)::int AS year
                        FROM workout_sessions ws
                        WHERE ws.user_id = :userId
                          AND EXISTS (SELECT 1 FROM workout_sets s
                                      WHERE s.session_id = ws.id AND s.user_id = ws.user_id AND s.performed)
                        ORDER BY year DESC""")
                .param("userId", userId)
                .query(Integer.class)
                .list();
    }

    /** Total time under tension in the year, or null when no performed set of the year has one recorded. */
    @Nullable Integer tutSeconds(UUID userId, int year) {
        return jdbc.sql("""
                        SELECT SUM(s.tut_seconds)::int
                        FROM workout_sets s
                        JOIN workout_sessions ws ON ws.id = s.session_id AND ws.user_id = s.user_id
                        WHERE s.user_id = :userId AND s.performed
                          AND ws.session_date >= make_date(:year, 1, 1) AND ws.session_date < make_date(:year + 1, 1, 1)""")
                .param("userId", userId)
                .param("year", year)
                .query(Integer.class)
                .optional()
                .orElse(null);
    }
}
