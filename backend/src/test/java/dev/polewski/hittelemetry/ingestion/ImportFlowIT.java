package dev.polewski.hittelemetry.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.polewski.hittelemetry.ingestion.csv.SourceFormat;
import dev.polewski.hittelemetry.TestcontainersConfiguration;
import dev.polewski.hittelemetry.shared.security.DevAuthenticationFilter;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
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

/** Full slice: REST -> pre-signed S3 PUT (LocalStack) -> S3 event -> SQS -> worker -> PostgreSQL. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"dev", "it"})
@Import(TestcontainersConfiguration.class)
class ImportFlowIT {

    private static final String CSV = """
            date,exercise,weight_kg,reps,tut_seconds,notes
            2026-03-14,Leg Press (Machine),140,8,95,Slow 4/4 cadence
            2026-03-14,Pullover,60,10,,
            2026-03-17,leg press machine,142.5,8,92,
            """;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AbandonedUploadSweeper sweeper;

    private final HttpClient s3Client = HttpClient.newHttpClient();
    private RestClient api;

    @BeforeEach
    void setUp() {
        api = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void importsUploadedCsvAndTreatsReimportAsDuplicates() throws Exception {
        var user = UUID.randomUUID();

        var first = createImport(user, "history.csv");
        assertThat(first.job().status()).isEqualTo("PENDING");
        upload(first, CSV);
        var firstResult = awaitTerminal(user, first.job().id());

        assertThat(firstResult.status()).isEqualTo("COMPLETED");
        assertThat(firstResult.totalRows()).isEqualTo(3);
        assertThat(firstResult.insertedRows()).isEqualTo(3);
        assertThat(firstResult.duplicateRows()).isZero();
        assertThat(firstResult.sourceFormat()).isEqualTo(SourceFormat.HIT_TELEMETRY);
        assertThat(firstResult.firstSessionDate()).isEqualTo(LocalDate.of(2026, 3, 14));
        assertThat(firstResult.lastSessionDate()).isEqualTo(LocalDate.of(2026, 3, 17));

        var second = createImport(user, "history-again.csv");
        upload(second, CSV);
        var secondResult = awaitTerminal(user, second.job().id());

        assertThat(secondResult.status()).isEqualTo("COMPLETED");
        assertThat(secondResult.insertedRows()).isZero();
        assertThat(secondResult.duplicateRows()).isEqualTo(3);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM workout_sets WHERE user_id = ?", Integer.class, user))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM exercises WHERE user_id = ?", Integer.class, user))
                .as("'Leg Press (Machine)' and 'leg press machine' normalize to one exercise")
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM workout_sessions WHERE user_id = ?", Integer.class, user))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT s.e1rm_kg FROM workout_sets s JOIN exercises e ON e.id = s.exercise_id
                WHERE s.user_id = ? AND e.normalized_name = 'leg-press-machine' AND s.weight_kg = 140""",
                BigDecimal.class, user)).isEqualByComparingTo("177.33");
    }

    @Test
    void marksJobFailedForInvalidCsv() throws Exception {
        var user = UUID.randomUUID();
        var created = createImport(user, "broken.csv");
        upload(created, "date,exercise\n2026-03-14,Leg Press\n");

        var result = awaitTerminal(user, created.job().id());

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.errorMessage()).contains("Missing required column(s)");
    }

    @Test
    void expiresJobsWhoseUploadNeverArrived() {
        var user = UUID.randomUUID();
        var abandoned = createImport(user, "abandoned.csv");
        var fresh = createImport(user, "fresh.csv");
        jdbc.update("UPDATE import_jobs SET created_at = now() - interval '1 hour' WHERE id = ?",
                abandoned.job().id());

        sweeper.expireAbandonedUploads();

        var expired = fetch(user, abandoned.job().id());
        assertThat(expired.status()).isEqualTo("FAILED");
        assertThat(expired.errorMessage()).isEqualTo(AbandonedUploadSweeper.REASON);
        assertThat(fetch(user, fresh.job().id()).status()).isEqualTo("PENDING");
    }

    @Test
    void importJobsAreInvisibleToOtherTenants() {
        var owner = UUID.randomUUID();
        var created = createImport(owner, "mine.csv");

        var status = api.get().uri("/api/imports/{id}", created.job().id())
                .header(DevAuthenticationFilter.DEV_USER_HEADER, UUID.randomUUID().toString())
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode();
                });

        assertThat(status).isEqualTo(HttpStatusCode.valueOf(404));
    }

    @Test
    void rejectsNonCsvFilenameWithProblemDetail() {
        var status = api.post().uri("/api/imports")
                .header(DevAuthenticationFilter.DEV_USER_HEADER, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("filename", "../evil.exe"))
                .exchange((_, response) -> {
                    assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.getStatusCode();
                });

        assertThat(status).isEqualTo(HttpStatusCode.valueOf(400));
    }

    private CreateImportResponse createImport(UUID user, String filename) {
        return api.post().uri("/api/imports")
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("filename", filename))
                .retrieve()
                .body(CreateImportResponse.class);
    }

    private void upload(CreateImportResponse created, String csv) throws Exception {
        var request = HttpRequest.newBuilder(created.uploadUrl())
                .method(created.method(), HttpRequest.BodyPublishers.ofString(csv));
        created.uploadHeaders().forEach(request::header);
        var response = s3Client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private ImportJobResponse awaitTerminal(UUID user, UUID jobId) {
        return await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(250))
                .until(() -> fetch(user, jobId), job -> job.completedAt() != null);
    }

    private ImportJobResponse fetch(UUID user, UUID jobId) {
        return api.get().uri("/api/imports/{id}", jobId)
                .header(DevAuthenticationFilter.DEV_USER_HEADER, user.toString())
                .retrieve()
                .body(ImportJobResponse.class);
    }
}
