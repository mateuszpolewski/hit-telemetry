package dev.polewski.hittelemetry.analytics;

import java.sql.Types;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Set-based upserts relying on database constraints for idempotency: exercises and sessions are
 * upserted on their natural keys, sets are inserted with {@code ON CONFLICT (user_id, row_hash) DO NOTHING}.
 */
@Component
class JdbcWorkoutSetImporter implements WorkoutSetImporter {

    private final JdbcClient jdbc;

    JdbcWorkoutSetImporter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public ImportSummary importSets(UUID userId, UUID importJobId, List<NewWorkoutSet> sets) {
        var exerciseIds = new HashMap<String, UUID>();
        var sessionIds = new HashMap<LocalDate, UUID>();
        int inserted = 0;

        for (var set : sets) {
            var exerciseId = exerciseIds.computeIfAbsent(set.exerciseNormalizedName(),
                    _ -> upsertExercise(userId, set.exerciseNormalizedName(), set.exerciseDisplayName()));
            var sessionId = sessionIds.computeIfAbsent(set.sessionDate(), date -> upsertSession(userId, date));
            inserted += insertSet(userId, importJobId, sessionId, exerciseId, set);
        }
        return new ImportSummary(inserted, sets.size() - inserted);
    }

    private UUID upsertExercise(UUID userId, String normalizedName, String displayName) {
        return jdbc.sql("""
                        INSERT INTO exercises (user_id, normalized_name, display_name)
                        VALUES (:userId, :normalizedName, :displayName)
                        ON CONFLICT (user_id, normalized_name) DO UPDATE SET normalized_name = EXCLUDED.normalized_name
                        RETURNING id""")
                .param("userId", userId)
                .param("normalizedName", normalizedName)
                .param("displayName", displayName)
                .query(UUID.class)
                .single();
    }

    private UUID upsertSession(UUID userId, LocalDate sessionDate) {
        return jdbc.sql("""
                        INSERT INTO workout_sessions (user_id, session_date)
                        VALUES (:userId, :sessionDate)
                        ON CONFLICT (user_id, session_date) DO UPDATE SET session_date = EXCLUDED.session_date
                        RETURNING id""")
                .param("userId", userId)
                .param("sessionDate", sessionDate)
                .query(UUID.class)
                .single();
    }

    private int insertSet(UUID userId, UUID importJobId, UUID sessionId, UUID exerciseId, NewWorkoutSet set) {
        return jdbc.sql("""
                        INSERT INTO workout_sets (user_id, session_id, exercise_id, import_job_id, row_hash, weight_kg,
                                                  reps, tut_seconds, e1rm_kg, reached_failure, set_order, notes)
                        VALUES (:userId, :sessionId, :exerciseId, :importJobId, :rowHash, :weightKg,
                                :reps, :tutSeconds, :e1rmKg, :reachedFailure, :setOrder, :notes)
                        ON CONFLICT (user_id, row_hash) DO NOTHING""")
                .param("userId", userId)
                .param("sessionId", sessionId)
                .param("exerciseId", exerciseId)
                .param("importJobId", importJobId)
                .param("rowHash", set.rowHash())
                .param("weightKg", set.weightKg())
                .param("reps", set.reps())
                .param("tutSeconds", set.tutSeconds(), Types.INTEGER)
                .param("e1rmKg", OneRepMaxEstimator.epley(set.weightKg(), set.reps()).orElse(null), Types.NUMERIC)
                .param("reachedFailure", set.reachedFailure())
                .param("setOrder", set.setOrder())
                .param("notes", set.notes(), Types.VARCHAR)
                .update();
    }
}
