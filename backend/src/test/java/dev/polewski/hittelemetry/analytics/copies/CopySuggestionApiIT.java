package dev.polewski.hittelemetry.analytics.copies;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.TestcontainersConfiguration;
import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import dev.polewski.hittelemetry.analytics.WorkoutSetImporter;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.CopySuggestion;
import dev.polewski.hittelemetry.analytics.copies.CopySuggestionMessages.DismissedRun;
import dev.polewski.hittelemetry.shared.security.DevAuthenticationFilter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"dev", "it"})
@Import(TestcontainersConfiguration.class)
class CopySuggestionApiIT {

    private static final LocalDate START = LocalDate.of(2026, 5, 9);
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
    void suggestsTheCopiesOfALongRunAndOnlyThatRun() {
        importWeekly("Leg Press", 0, 11, "80", 7, "40", 3);
        importWeekly("Pullover", 0, 9, "60", 10, null, 0);

        var suggestions = suggestions(user);

        assertThat(suggestions).hasSize(1);
        var legPress = suggestions.getFirst();
        assertThat(legPress.exerciseName()).isEqualTo("Leg Press");
        assertThat(legPress.originalDate()).isEqualTo(START);
        assertThat(legPress.from()).isEqualTo(START.plusWeeks(1));
        assertThat(legPress.to()).isEqualTo(START.plusWeeks(10));
        assertThat(legPress.sessionCount()).isEqualTo(10);
        assertThat(legPress.sets()).extracting(set -> set.weightKg().toPlainString() + "x" + set.reps())
                .containsExactly("80x7", "40x3");
        assertThat(suggestions(UUID.randomUUID())).isEmpty();
    }

    @Test
    void stopsSuggestingOnceTheCopiesAreExcluded() {
        importWeekly("Leg Press", 0, 10, "80", 7, null, 0);
        var suggestion = suggestions(user).getFirst();

        request(api.put().uri("/api/exercises/{id}/performed", suggestion.exerciseId()),
                Map.of("from", suggestion.from().toString(), "to", suggestion.to().toString(), "performed", false))
                .retrieve().toBodilessEntity();

        assertThat(suggestions(user)).isEmpty();
    }

    @Test
    void dismissedRunsStayHiddenUntilTheyGrow() {
        importWeekly("Leg Press", 0, 10, "80", 7, null, 0);
        var suggestion = suggestions(user).getFirst();

        var status = request(api.post().uri("/api/copy-suggestions/dismissals"), Map.of(
                "exerciseId", suggestion.exerciseId().toString(),
                "originalDate", suggestion.originalDate().toString(),
                "to", suggestion.to().toString()))
                .retrieve().toBodilessEntity().getStatusCode().value();
        assertThat(status).isEqualTo(204);
        assertThat(suggestions(user)).isEmpty();

        importWeekly("Leg Press", 10, 1, "80", 7, null, 0);
        assertThat(suggestions(user)).singleElement()
                .satisfies(grown -> assertThat(grown.to()).isEqualTo(START.plusWeeks(10)));
    }

    @Test
    void listsDismissedRunsAndUndoesThem() {
        importWeekly("Leg Press", 0, 10, "80", 7, null, 0);
        var suggestion = suggestions(user).getFirst();
        dismiss(suggestion);

        assertThat(dismissals(user)).containsExactly(new DismissedRun(suggestion.exerciseId(), "Leg Press",
                suggestion.originalDate(), suggestion.to()));
        assertThat(dismissals(UUID.randomUUID())).isEmpty();

        var status = api.delete().uri("/api/copy-suggestions/dismissals/{exerciseId}/{originalDate}",
                        suggestion.exerciseId(), suggestion.originalDate())
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().toBodilessEntity().getStatusCode().value();

        assertThat(status).isEqualTo(204);
        assertThat(dismissals(user)).isEmpty();
        assertThat(suggestions(user)).containsExactly(suggestion);
    }

    @Test
    void undoRejectsUnknownForeignAndMalformedDismissals() {
        importWeekly("Leg Press", 0, 10, "80", 7, null, 0);
        var suggestion = suggestions(user).getFirst();
        dismiss(suggestion);
        var path = "/api/copy-suggestions/dismissals/" + suggestion.exerciseId() + "/";

        assertThat(undoStatus(path + suggestion.originalDate(), UUID.randomUUID())).isEqualTo(404);
        assertThat(undoStatus(path + suggestion.from(), user)).isEqualTo(404);
        assertThat(undoStatus(path + "yesterday", user)).isEqualTo(400);
        assertThat(dismissals(user)).hasSize(1);
    }

    @Test
    void rejectsInvalidAndForeignDismissals() {
        importWeekly("Leg Press", 0, 10, "80", 7, null, 0);
        var exerciseId = suggestions(user).getFirst().exerciseId().toString();

        assertThat(problemStatus(Map.of("exerciseId", exerciseId, "originalDate", START.toString(),
                "to", START.minusDays(1).toString()), user)).isEqualTo(400);
        assertThat(problemStatus(Map.of("exerciseId", exerciseId, "originalDate", START.toString()), user))
                .isEqualTo(400);
        assertThat(problemStatus(Map.of("exerciseId", exerciseId, "originalDate", START.toString(),
                "to", START.toString()), UUID.randomUUID())).isEqualTo(404);
        assertThat(suggestions(user)).hasSize(1);
    }

    private List<CopySuggestion> suggestions(UUID asUser) {
        return api.get().uri("/api/copy-suggestions")
                .header(DevAuthenticationFilter.DEV_USER_HEADER, asUser.toString())
                .retrieve().body(new ParameterizedTypeReference<>() {});
    }

    private List<DismissedRun> dismissals(UUID asUser) {
        return api.get().uri("/api/copy-suggestions/dismissals")
                .header(DevAuthenticationFilter.DEV_USER_HEADER, asUser.toString())
                .retrieve().body(new ParameterizedTypeReference<>() {});
    }

    private void dismiss(CopySuggestion suggestion) {
        request(api.post().uri("/api/copy-suggestions/dismissals"), Map.of(
                "exerciseId", suggestion.exerciseId().toString(),
                "originalDate", suggestion.originalDate().toString(),
                "to", suggestion.to().toString()))
                .retrieve().toBodilessEntity();
    }

    private int undoStatus(String path, UUID asUser) {
        return api.delete().uri(path)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, asUser.toString())
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode().value();
                });
    }

    private RestClient.RequestBodySpec request(RestClient.RequestBodySpec spec, Map<String, ?> body) {
        return (RestClient.RequestBodySpec) spec
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    private int problemStatus(Map<String, ?> body, UUID asUser) {
        return api.post().uri("/api/copy-suggestions/dismissals")
                .header(DevAuthenticationFilter.DEV_USER_HEADER, asUser.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode().value();
                });
    }

    /** Weekly sessions {@code fromWeek}.. of one exercise, each with a working set and an optional drop set. */
    private void importWeekly(String exercise, int fromWeek, int weeks, String weightKg, int reps,
            String dropWeightKg, int dropReps) {
        var sets = new ArrayList<NewWorkoutSet>();
        for (var week = fromWeek; week < fromWeek + weeks; week++) {
            var date = START.plusWeeks(week);
            sets.add(set(date, exercise, weightKg, reps, 1));
            if (dropWeightKg != null) {
                sets.add(set(date, exercise, dropWeightKg, dropReps, 2));
            }
        }
        var jobId = UUID.randomUUID();
        jdbc.update("INSERT INTO import_jobs (id, user_id, s3_key, original_filename) VALUES (?, ?, ?, 'seed.csv')",
                jobId, user, "imports/%s/%s.csv".formatted(user, jobId));
        importer.importSets(user, jobId, sets);
    }

    private static NewWorkoutSet set(LocalDate date, String exercise, String weightKg, int reps, int order) {
        return new NewWorkoutSet(date, exercise, exercise.toLowerCase(), new BigDecimal(weightKg), reps, null, true,
                order, null, "%064x".formatted(ROW.incrementAndGet()));
    }
}
