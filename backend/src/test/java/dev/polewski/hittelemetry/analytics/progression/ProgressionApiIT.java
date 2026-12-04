package dev.polewski.hittelemetry.analytics.progression;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.TestcontainersConfiguration;
import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import dev.polewski.hittelemetry.analytics.WorkoutSetImporter;
import dev.polewski.hittelemetry.shared.security.DevAuthenticationFilter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"dev", "it"})
@Import(TestcontainersConfiguration.class)
class ProgressionApiIT {

    private static final LocalDate START = LocalDate.of(2026, 3, 3);
    private static final AtomicInteger ROW = new AtomicInteger();

    @LocalServerPort
    private int port;

    @Autowired
    private WorkoutSetImporter importer;

    @Autowired
    private JdbcTemplate jdbc;

    private RestClient api;
    private UUID user;

    @BeforeEach
    void setUp() {
        api = RestClient.builder().baseUrl("http://localhost:" + port).build();
        user = UUID.randomUUID();
    }

    @Test
    void summarisesExercisesMostRecentlyTrainedFirst() {
        importSets(
                set(0, "Leg Press", "100", 8), set(1, "Leg Press", "105", 8),
                set(0, "Pullover", "50", 10), set(2, "Pullover", "52.5", 10));

        var exercises = api.get().uri("/api/exercises").header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(new ParameterizedTypeReference<List<ProgressionResponses.ExerciseSummary>>() {});

        assertThat(exercises).extracting(ProgressionResponses.ExerciseSummary::name)
                .containsExactly("Pullover", "Leg Press");
        var pullover = exercises.getFirst();
        assertThat(pullover.sessionCount()).isEqualTo(2);
        assertThat(pullover.firstSessionDate()).isEqualTo(START);
        assertThat(pullover.lastSessionDate()).isEqualTo(START.plusWeeks(2));
        assertThat(pullover.latestE1rmKg()).isEqualByComparingTo("70.00");
        assertThat(pullover.trend().status()).isEqualTo("PROGRESSING");
    }

    @Test
    void returnsTopSetPerSessionWithRecordsAndPlateau() {
        importSets(
                set(0, "Leg Press", "100", 8),
                set(1, "Leg Press", "110", 8), set(1, "Leg Press", "80", 12),
                set(2, "Leg Press", "105", 8),
                set(3, "Leg Press", "110", 7),
                set(4, "Leg Press", "108", 8));
        var exerciseId = exerciseId("leg press");

        var progression = progression(exerciseId);

        assertThat(progression.sessions()).hasSize(5);
        assertThat(progression.sessions()).extracting(ProgressionResponses.SessionPoint::personalRecord)
                .containsExactly(false, true, false, false, false);
        assertThat(progression.sessions().get(1).weightKg()).isEqualByComparingTo("110");
        assertThat(progression.bestE1rmKg()).isEqualByComparingTo("139.33");
        assertThat(progression.trend())
                .isEqualTo(new ProgressionResponses.TrendResponse("PLATEAU", 3, START.plusWeeks(1)));
    }

    @Test
    void exerciseDroppedWellBeforeTheLatestWorkoutIsInactive() {
        importSets(
                set(0, "Leg Extension", "50", 10), set(1, "Leg Extension", "55", 10),
                set(0, "Leg Press", "100", 8), set(8, "Leg Press", "110", 8));

        var exercises = api.get().uri("/api/exercises").header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(new ParameterizedTypeReference<List<ProgressionResponses.ExerciseSummary>>() {});

        assertThat(exercises).extracting(summary -> summary.name() + " " + summary.trend().status())
                .containsExactly("Leg Press PROGRESSING", "Leg Extension INACTIVE");
        assertThat(progression(exerciseId("leg extension")).trend())
                .isEqualTo(new ProgressionResponses.TrendResponse("INACTIVE", 0, START.plusWeeks(1)));
    }

    @Test
    void setsMarkedNotPerformedNoLongerCountAsTraining() {
        importSets(
                set(0, "Leg Extension", "50", 10), set(1, "Leg Extension", "55", 10),
                set(7, "Leg Extension", "60", 10), set(8, "Leg Extension", "60", 10),
                set(0, "Leg Press", "100", 8), set(8, "Leg Press", "110", 8));
        jdbc.update("""
                UPDATE workout_sets s SET performed = false FROM workout_sessions ws, exercises e
                WHERE ws.id = s.session_id AND e.id = s.exercise_id AND s.user_id = ?
                  AND e.normalized_name = 'leg extension' AND ws.session_date >= ?""",
                user, START.plusWeeks(7));

        var legExtension = exercises().stream().filter(e -> e.name().equals("Leg Extension")).findFirst()
                .orElseThrow();
        assertThat(legExtension.sessionCount()).isEqualTo(2);
        assertThat(legExtension.lastSessionDate()).isEqualTo(START.plusWeeks(1));
        assertThat(legExtension.trend().status()).isEqualTo("INACTIVE");

        var sessions = progression(exerciseId("leg extension")).sessions();
        assertThat(sessions).extracting(ProgressionResponses.SessionPoint::performed)
                .containsExactly(true, true, false, false);
        assertThat(sessions.getLast().e1rmKg()).isNull();
    }

    @Test
    void exercisesOfOtherTenantsAreNotFound() {
        importSets(set(0, "Leg Press", "100", 8));
        var exerciseId = exerciseId("leg press");

        var status = api.get().uri("/api/exercises/{id}/progression", exerciseId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, UUID.randomUUID().toString())
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode();
                });

        assertThat(status).isEqualTo(HttpStatusCode.valueOf(404));
    }

    private List<ProgressionResponses.ExerciseSummary> exercises() {
        return api.get().uri("/api/exercises").header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(new ParameterizedTypeReference<List<ProgressionResponses.ExerciseSummary>>() {});
    }

    private ProgressionResponses.ExerciseProgression progression(UUID exerciseId) {
        return api.get().uri("/api/exercises/{id}/progression", exerciseId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(ProgressionResponses.ExerciseProgression.class);
    }

    private UUID exerciseId(String normalizedName) {
        return jdbc.queryForObject("SELECT id FROM exercises WHERE user_id = ? AND normalized_name = ?", UUID.class,
                user, normalizedName);
    }

    private void importSets(NewWorkoutSet... sets) {
        var jobId = UUID.randomUUID();
        jdbc.update("INSERT INTO import_jobs (id, user_id, s3_key, original_filename) VALUES (?, ?, ?, 'seed.csv')",
                jobId, user, "imports/%s/%s.csv".formatted(user, jobId));
        importer.importSets(user, jobId, List.of(sets));
    }

    private static NewWorkoutSet set(int week, String exercise, String weightKg, int reps) {
        var hash = "%064x".formatted(ROW.incrementAndGet());
        return new NewWorkoutSet(START.plusWeeks(week), exercise, exercise.toLowerCase(), new BigDecimal(weightKg),
                reps, 90, true, 1, null, hash);
    }
}
