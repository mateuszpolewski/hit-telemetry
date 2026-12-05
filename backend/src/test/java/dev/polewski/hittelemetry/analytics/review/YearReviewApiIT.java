package dev.polewski.hittelemetry.analytics.review;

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
class YearReviewApiIT {

    /** A Monday. */
    private static final LocalDate START = LocalDate.of(2025, 12, 1);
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
    void listsYearsWithPerformedWorkoutsMostRecentFirst() {
        importSets(set(0, "Leg Press", "100", 8), set(6, "Leg Press", "105", 8));

        var years = api.get().uri("/api/year-reviews").header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(new ParameterizedTypeReference<List<Integer>>() {});

        assertThat(years).containsExactly(2026, 2025);
    }

    @Test
    void reviewsTheYearWithRecordsAsTheyStoodAtItsEnd() {
        importSets(
                set(0, "Leg Press", "100", 8), set(2, "Leg Press", "100", 8),
                set(5, "Leg Press", "105", 8), set(5, "Pullover", "50", 10),
                set(6, "Leg Press", "110", 8), set(6, "Pullover", "55", 10),
                set(8, "Leg Press", "120", 8));

        var review = review(2026);

        assertThat(review.workouts()).isEqualTo(3);
        assertThat(review.previousYearWorkouts()).isEqualTo(2);
        assertThat(review.startsAtFirstWorkout()).isFalse();
        assertThat(review.records()).isEqualTo(4);
        assertThat(review.workoutsWithRecord()).isEqualTo(3);
        assertThat(review.tutSeconds()).isEqualTo(5 * 90);
        assertThat(review.gains()).extracting(YearReview.Gain::name).containsExactly("Leg Press", "Pullover");
        assertThat(review.rhythm().weeks()).extracting(TrainingRhythm.Week::workouts)
                .containsExactly(0, 1, 1, 0, 1);
        assertThat(review.rhythm().rests()).extracting(TrainingRhythm.Rest::days).containsExactly(21, 7, 14);
    }

    @Test
    void setsMarkedNotPerformedAreLeftOut() {
        importSets(set(0, "Leg Press", "100", 8), set(1, "Leg Press", "110", 8));
        jdbc.update("""
                UPDATE workout_sets s SET performed = false FROM workout_sessions ws
                WHERE ws.id = s.session_id AND s.user_id = ? AND ws.session_date = ?""", user, START.plusWeeks(1));

        var review = review(2025);

        assertThat(review.workouts()).isEqualTo(1);
        assertThat(review.records()).isZero();
        assertThat(review.tutSeconds()).isEqualTo(90);
    }

    @Test
    void aYearWithoutWorkoutsAndOtherTenantsDataAreNotFound() {
        importSets(set(0, "Leg Press", "100", 8));

        assertThat(status(user, 2024)).isEqualTo(HttpStatusCode.valueOf(404));
        assertThat(status(UUID.randomUUID(), 2025)).isEqualTo(HttpStatusCode.valueOf(404));
        assertThat(status(user, 10_000)).isEqualTo(HttpStatusCode.valueOf(400));
    }

    private HttpStatusCode status(UUID asUser, int year) {
        return api.get().uri("/api/year-reviews/{year}", year)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, asUser.toString())
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode();
                });
    }

    private YearReview review(int year) {
        return api.get().uri("/api/year-reviews/{year}", year)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve().body(YearReview.class);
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
