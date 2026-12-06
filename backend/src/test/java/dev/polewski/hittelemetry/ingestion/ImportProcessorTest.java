package dev.polewski.hittelemetry.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.polewski.hittelemetry.analytics.ImportSummary;
import dev.polewski.hittelemetry.analytics.WorkoutSetImporter;
import dev.polewski.hittelemetry.ingestion.csv.FileContents;
import dev.polewski.hittelemetry.ingestion.csv.SourceFormat;
import io.awspring.cloud.s3.S3Resource;
import io.awspring.cloud.s3.S3Template;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.core.exception.SdkClientException;

class ImportProcessorTest {

    private static final String KEY = "imports/user/job.csv";
    private static final Instant NOW = Instant.parse("2026-03-14T18:00:00Z");
    private static final String VALID_CSV = """
            date,exercise,weight_kg,reps
            2026-03-14,Leg Press,140,8
            2026-03-14,Pullover,60,10
            """;

    private final ImportJobRepository repository = mock(ImportJobRepository.class);
    private final WorkoutSetImporter importer = mock(WorkoutSetImporter.class);
    private final S3Template s3Template = mock(S3Template.class);
    private final ImportJob job = ImportJob.create(UUID.randomUUID(), UUID.randomUUID(), KEY, "h.csv", NOW);
    private ImportProcessor processor;

    @BeforeEach
    void setUp() {
        var properties = new IngestionProperties("bucket", "imports/", "queue", Duration.ofMinutes(10), Duration.ofMinutes(5),
                DataSize.ofKilobytes(1), 3);
        processor = new ImportProcessor(repository, importer, s3Template, properties,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, ZoneOffset.UTC));
        when(repository.findByS3KeyForUpdate(KEY)).thenReturn(Optional.of(job));
    }

    private void objectContains(String csv) throws Exception {
        var resource = mock(S3Resource.class);
        var bytes = csv.getBytes(StandardCharsets.UTF_8);
        when(resource.contentLength()).thenReturn((long) bytes.length);
        when(resource.getInputStream()).thenReturn(new ByteArrayInputStream(bytes));
        when(s3Template.download("bucket", KEY)).thenReturn(resource);
    }

    @Test
    void completesJobWithImportCounts() throws Exception {
        objectContains(VALID_CSV);
        when(importer.importSets(any(), any(), anyList())).thenReturn(new ImportSummary(1, 1));

        processor.process(KEY, 1);

        assertThat(job.status()).isEqualTo(new ImportStatus.Completed(2, 1, 1,
                new FileContents(SourceFormat.HIT_TELEMETRY, LocalDate.of(2026, 3, 14), LocalDate.of(2026, 3, 14)),
                NOW));
    }

    @Test
    void failsJobWithoutRetryOnInvalidCsv() throws Exception {
        objectContains("date,exercise\n2026-03-14,Leg Press\n");

        processor.process(KEY, 1);

        assertThat(job.status()).isInstanceOfSatisfying(ImportStatus.Failed.class,
                failed -> assertThat(failed.errorMessage()).startsWith("Missing required column(s)"));
        verifyNoInteractions(importer);
    }

    @Test
    void failsJobWhenFileExceedsSizeLimit() throws Exception {
        objectContains(VALID_CSV.repeat(20));

        processor.process(KEY, 1);

        assertThat(job.status()).isInstanceOfSatisfying(ImportStatus.Failed.class,
                failed -> assertThat(failed.errorMessage()).contains("limit"));
    }

    @Test
    void rethrowsTransientFailureAndKeepsJobProcessingForRetry() {
        when(s3Template.download("bucket", KEY)).thenThrow(SdkClientException.create("connection reset"));

        assertThatThrownBy(() -> processor.process(KEY, 1)).isInstanceOf(SdkClientException.class);
        assertThat(job.status()).isEqualTo(new ImportStatus.Processing());
    }

    @Test
    void marksJobFailedOnFinalAttemptBeforeMessageMovesToDlq() {
        when(s3Template.download("bucket", KEY)).thenThrow(SdkClientException.create("connection reset"));

        assertThatThrownBy(() -> processor.process(KEY, 3)).isInstanceOf(SdkClientException.class);
        assertThat(job.status()).isEqualTo(new ImportStatus.Failed("Import failed after 3 attempts", NOW));
    }

    @Test
    void skipsRedeliveryOfFinishedJob() {
        job.start();
        job.complete(2, 2, 0, new FileContents(SourceFormat.GENERIC, null, null), NOW);

        processor.process(KEY, 2);

        verifyNoInteractions(s3Template, importer);
    }

    @Test
    void ignoresObjectsWithoutRegisteredJob() {
        when(repository.findByS3KeyForUpdate(KEY)).thenReturn(Optional.empty());

        processor.process(KEY, 1);

        verifyNoInteractions(s3Template, importer);
    }
}
