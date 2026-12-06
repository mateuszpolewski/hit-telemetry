package dev.polewski.hittelemetry.analytics.sessions;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.TestcontainersConfiguration;
import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import dev.polewski.hittelemetry.analytics.WorkoutSetImporter;
import dev.polewski.hittelemetry.shared.security.DevAuthenticationFilter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"dev", "it"})
@Import(TestcontainersConfiguration.class)
class SessionApiIT {

    private static final LocalDate DATE = LocalDate.of(2026, 3, 3);
    private static final AtomicInteger ROW = new AtomicInteger();

    @LocalServerPort
    private int port;

    @Autowired
    private WorkoutSetImporter importer;

    @Autowired
    private JdbcTemplate jdbc;

    private RestClient api;
    private UUID user;
    private NewWorkoutSet legPress;
    private NewWorkoutSet pullover;

    @BeforeEach
    void setUp() {
        api = RestClient.builder().baseUrl("http://localhost:" + port).build();
        user = UUID.randomUUID();
        legPress = set("Leg Press", "140", 8, 95);
        pullover = set("Pullover", "60", 10, null);
        importSets(legPress, pullover);
    }

    @Test
    void returnsSessionWithItsSetsByExercise() {
        var session = getSession(sessionId());

        assertThat(session.date()).isEqualTo(DATE);
        assertThat(session.notes()).isNull();
        assertThat(session.sets()).extracting(SessionMessages.SetDetail::exerciseName)
                .containsExactly("Leg Press", "Pullover");
        assertThat(session.sets().getFirst().tutSeconds()).isEqualTo(95);
        assertThat(session.sets().getFirst().e1rmKg()).isEqualByComparingTo("177.33");
    }

    @Test
    void savesTrimmedNotesAndClearsBlankOnes() {
        var sessionId = sessionId();

        var updated = patch("/api/sessions/{id}", sessionId, Map.of("notes", "  Slept badly, still hit 8 reps  "))
                .body(SessionMessages.SessionDetail.class);
        assertThat(updated.notes()).isEqualTo("Slept badly, still hit 8 reps");

        patch("/api/sessions/{id}", sessionId, Map.of("notes", "   ")).toBodilessEntity();
        assertThat(getSession(sessionId).notes()).isNull();
    }

    @Test
    void editsTimeUnderTensionAndKeepsTheEditOnReimport() {
        var setId = getSession(sessionId()).sets().getLast().id();

        var updated = patch("/api/sets/{id}", setId, Map.of("tutSeconds", 88)).body(SessionMessages.SetDetail.class);
        assertThat(updated.tutSeconds()).isEqualTo(88);
        assertThat(updated.exerciseName()).isEqualTo("Pullover");

        importSets(pullover);
        assertThat(getSession(sessionId()).sets().getLast().tutSeconds()).isEqualTo(88);

        var cleared = new HashMap<String, Object>();
        cleared.put("tutSeconds", null);
        assertThat(patch("/api/sets/{id}", setId, cleared).body(SessionMessages.SetDetail.class).tutSeconds())
                .isNull();
    }

    @Test
    void marksASetNotPerformedWithoutTouchingItsTutAndKeepsItOnReimport() {
        var setId = getSession(sessionId()).sets().getFirst().id();
        assertThat(getSession(sessionId()).sets().getFirst().performed()).isTrue();

        var updated = put("/api/sets/{id}/performed", setId, Map.of("performed", false))
                .body(SessionMessages.SetDetail.class);
        assertThat(updated.performed()).isFalse();
        assertThat(updated.tutSeconds()).isEqualTo(95);

        importSets(legPress);
        assertThat(getSession(sessionId()).sets().getFirst().performed()).isFalse();

        assertThat(put("/api/sets/{id}/performed", setId, Map.of("performed", true))
                .body(SessionMessages.SetDetail.class).performed()).isTrue();
    }

    @Test
    void marksOneExerciseNotPerformedAcrossADateRangeAndBack() {
        var copiedWeek = DATE.plusWeeks(1);
        var realWeek = DATE.plusWeeks(2);
        importSets(set(copiedWeek, "Leg Press", "140", 8, null), set(copiedWeek, "Leg Press", "60", 3, null),
                set(copiedWeek, "Pullover", "60", 10, null), set(realWeek, "Leg Press", "142.5", 8, null));
        var legPressId = getSession(sessionId()).sets().getFirst().exerciseId();
        var range = Map.of("from", DATE.toString(), "to", copiedWeek.toString(), "performed", false);

        var result = put("/api/exercises/{id}/performed", legPressId, range)
                .body(SessionMessages.PerformedRangeResult.class);
        assertThat(result).isEqualTo(new SessionMessages.PerformedRangeResult(3, 2));
        assertThat(performedByExercise(DATE)).containsExactly(false, true);
        assertThat(performedByExercise(copiedWeek)).containsExactly(false, false, true);
        assertThat(performedByExercise(realWeek)).containsExactly(true);

        assertThat(put("/api/exercises/{id}/performed", legPressId, range)
                .body(SessionMessages.PerformedRangeResult.class))
                .isEqualTo(new SessionMessages.PerformedRangeResult(0, 0));

        importSets(legPress);
        assertThat(performedByExercise(DATE)).containsExactly(false, true);

        var restore = Map.of("from", DATE.toString(), "to", DATE.toString(), "performed", true);
        assertThat(put("/api/exercises/{id}/performed", legPressId, restore)
                .body(SessionMessages.PerformedRangeResult.class))
                .isEqualTo(new SessionMessages.PerformedRangeResult(1, 1));
        assertThat(performedByExercise(copiedWeek)).containsExactly(false, false, true);
    }

    @Test
    void rejectsInvalidRangesAndForeignExercises() {
        var legPressId = getSession(sessionId()).sets().getFirst().exerciseId();
        var range = Map.of("from", DATE.toString(), "to", DATE.toString(), "performed", false);

        assertThat(problemStatus(putRequest("/api/exercises/{id}/performed", legPressId,
                Map.of("from", DATE.toString(), "to", DATE.minusDays(1).toString(), "performed", false))))
                .isEqualTo(400);
        assertThat(problemStatus(putRequest("/api/exercises/{id}/performed", legPressId,
                Map.of("from", DATE.toString(), "to", DATE.toString())))).isEqualTo(400);
        assertThat(problemStatus(putRequest("/api/exercises/{id}/performed", UUID.randomUUID(), range)))
                .isEqualTo(404);
        assertThat(problemStatus(api.put().uri("/api/exercises/{id}/performed", legPressId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(range))).isEqualTo(404);
        assertThat(performedByExercise(DATE)).containsExactly(true, true);
    }

    @Test
    void rejectsInvalidValuesWithProblemDetail() {
        var setId = getSession(sessionId()).sets().getFirst().id();

        assertThat(problemStatus(patchRequest("/api/sets/{id}", setId, Map.of("tutSeconds", -1)))).isEqualTo(400);
        assertThat(problemStatus(patchRequest("/api/sets/{id}", setId, Map.of("tutSeconds", 3601)))).isEqualTo(400);
        assertThat(problemStatus(patchRequest("/api/sessions/{id}", sessionId(),
                Map.of("notes", "x".repeat(SessionMessages.MAX_NOTES_LENGTH + 1))))).isEqualTo(400);
        assertThat(problemStatus(putRequest("/api/sets/{id}/performed", setId, Map.of()))).isEqualTo(400);
    }

    @Test
    void otherTenantsCannotReadOrEdit() {
        var sessionId = sessionId();
        var setId = getSession(sessionId).sets().getFirst().id();
        var stranger = UUID.randomUUID().toString();

        assertThat(problemStatus(api.get().uri("/api/sessions/{id}", sessionId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, stranger))).isEqualTo(404);
        assertThat(problemStatus(api.patch().uri("/api/sets/{id}", setId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, stranger)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("tutSeconds", 1)))).isEqualTo(404);
        assertThat(problemStatus(api.put().uri("/api/sets/{id}/performed", setId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, stranger)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("performed", false)))).isEqualTo(404);
        var set = getSession(sessionId).sets().getFirst();
        assertThat(set.tutSeconds()).isEqualTo(95);
        assertThat(set.performed()).isTrue();
    }

    private SessionMessages.SessionDetail getSession(UUID sessionId) {
        return api.get().uri("/api/sessions/{id}", sessionId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(SessionMessages.SessionDetail.class);
    }

    private RestClient.RequestBodySpec patchRequest(String uri, UUID id, Map<String, ?> body) {
        return (RestClient.RequestBodySpec) api.patch().uri(uri, id)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    private RestClient.ResponseSpec patch(String uri, UUID id, Map<String, ?> body) {
        return patchRequest(uri, id, body).retrieve();
    }

    private RestClient.RequestBodySpec putRequest(String uri, UUID id, Map<String, ?> body) {
        return (RestClient.RequestBodySpec) api.put().uri(uri, id)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    private RestClient.ResponseSpec put(String uri, UUID id, Map<String, ?> body) {
        return putRequest(uri, id, body).retrieve();
    }

    private static int problemStatus(RestClient.RequestHeadersSpec<?> request) {
        return request.exchange((_, response) -> {
            assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
            return response.getStatusCode();
        }).value();
    }

    private UUID sessionId() {
        return jdbc.queryForObject("SELECT id FROM workout_sessions WHERE user_id = ? AND session_date = ?",
                UUID.class, user, DATE);
    }

    /** Performed flags of the session on {@code date}, ordered by exercise name then set order. */
    private List<Boolean> performedByExercise(LocalDate date) {
        var sessionId = jdbc.queryForObject("SELECT id FROM workout_sessions WHERE user_id = ? AND session_date = ?",
                UUID.class, user, date);
        return getSession(sessionId).sets().stream().map(SessionMessages.SetDetail::performed).toList();
    }

    private void importSets(NewWorkoutSet... sets) {
        var jobId = UUID.randomUUID();
        jdbc.update("INSERT INTO import_jobs (id, user_id, s3_key, original_filename) VALUES (?, ?, ?, 'seed.csv')",
                jobId, user, "imports/%s/%s.csv".formatted(user, jobId));
        importer.importSets(user, jobId, List.of(sets));
    }

    private static NewWorkoutSet set(String exercise, String weightKg, int reps, Integer tutSeconds) {
        return set(DATE, exercise, weightKg, reps, tutSeconds);
    }

    private static NewWorkoutSet set(LocalDate date, String exercise, String weightKg, int reps, Integer tutSeconds) {
        return new NewWorkoutSet(date, exercise, exercise.toLowerCase(), new BigDecimal(weightKg), reps, tutSeconds,
                true, 1, null, "%064x".formatted(ROW.incrementAndGet()));
    }
}
