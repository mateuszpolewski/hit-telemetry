package dev.polewski.hittelemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles({"dev", "it"})
@Import(TestcontainersConfiguration.class)
class SchemaMigrationIT {

    private static final String ROW_HASH = "a".repeat(64);
    private static final AtomicInteger SESSION_DAY_OFFSET = new AtomicInteger();

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void appliesInitialSchema() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
    }

    @Test
    void rejectsDuplicateRowHashForSameUserButAllowsOtherTenants() {
        var userA = UUID.randomUUID();
        var userB = UUID.randomUUID();
        insertSet(userA, ROW_HASH);

        assertThatThrownBy(() -> insertSet(userA, ROW_HASH)).isInstanceOf(DataIntegrityViolationException.class);
        insertSet(userB, ROW_HASH);
    }

    @Test
    void preventsSetsReferencingAnotherTenantsSession() {
        var owner = UUID.randomUUID();
        var intruder = UUID.randomUUID();
        var foreignSession = insertSession(owner);
        var intruderExercise = insertExercise(intruder);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO workout_sets (user_id, session_id, exercise_id, row_hash, weight_kg, reps)
                VALUES (?, ?, ?, ?, 100, 8)""", intruder, foreignSession, intruderExercise, ROW_HASH))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertSet(UUID userId, String rowHash) {
        jdbc.update("""
                INSERT INTO workout_sets (user_id, session_id, exercise_id, row_hash, weight_kg, reps)
                VALUES (?, ?, ?, ?, 100, 8)""", userId, insertSession(userId), insertExercise(userId), rowHash);
    }

    private UUID insertSession(UUID userId) {
        return jdbc.queryForObject("""
                INSERT INTO workout_sessions (user_id, session_date)
                VALUES (?, CURRENT_DATE - ?) RETURNING id""",
                UUID.class, userId, SESSION_DAY_OFFSET.incrementAndGet());
    }

    private UUID insertExercise(UUID userId) {
        return jdbc.queryForObject("""
                INSERT INTO exercises (user_id, normalized_name, display_name)
                VALUES (?, ?, 'Leg Press') RETURNING id""", UUID.class, userId, "leg-press-" + UUID.randomUUID());
    }
}
