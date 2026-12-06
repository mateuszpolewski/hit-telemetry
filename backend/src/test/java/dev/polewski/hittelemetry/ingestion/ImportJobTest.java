package dev.polewski.hittelemetry.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.polewski.hittelemetry.shared.error.InvalidStateException;
import dev.polewski.hittelemetry.ingestion.csv.FileContents;
import dev.polewski.hittelemetry.ingestion.csv.SourceFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportJobTest {

    private static final Instant NOW = Instant.parse("2026-03-14T18:00:00Z");
    private static final FileContents CONTENTS =
            new FileContents(SourceFormat.FITNOTES, LocalDate.of(2025, 3, 12), LocalDate.of(2026, 11, 27));

    private static ImportJob newJob() {
        return ImportJob.create(UUID.randomUUID(), UUID.randomUUID(), "imports/u/j.csv", "history.csv", NOW);
    }

    @Test
    void startsPending() {
        var job = newJob();
        assertThat(job.status()).isEqualTo(new ImportStatus.Pending());
        assertThat(job.isNew()).isTrue();
    }

    @Test
    void completesAfterProcessing() {
        var job = newJob();
        job.start();
        job.complete(10, 7, 3, CONTENTS, NOW.plusSeconds(5));

        assertThat(job.status()).isEqualTo(new ImportStatus.Completed(10, 7, 3, CONTENTS, NOW.plusSeconds(5)));
        assertThat(job.status().isTerminal()).isTrue();
    }

    @Test
    void restartingAProcessingJobIsAllowedForRedelivery() {
        var job = newJob();
        job.start();
        job.start();
        assertThat(job.status()).isEqualTo(new ImportStatus.Processing());
    }

    @Test
    void cannotCompleteWithoutStarting() {
        assertThatThrownBy(() -> newJob().complete(1, 1, 0, CONTENTS, NOW)).isInstanceOf(InvalidStateException.class);
    }

    @Test
    void terminalJobsRejectFurtherTransitions() {
        var job = newJob();
        job.fail("bad file", NOW);

        assertThat(job.status()).isEqualTo(new ImportStatus.Failed("bad file", NOW));
        assertThatThrownBy(job::start).isInstanceOf(InvalidStateException.class);
        assertThatThrownBy(() -> job.fail("again", NOW)).isInstanceOf(InvalidStateException.class);
    }

    @Test
    void truncatesLongErrorMessages() {
        var job = newJob();
        job.fail("x".repeat(5000), NOW);

        var failed = (ImportStatus.Failed) job.status();
        assertThat(failed.errorMessage()).hasSize(ImportJob.MAX_ERROR_MESSAGE_LENGTH);
    }

    @Test
    void responseExposesCountsOnlyWhenCompleted() {
        var job = newJob();
        assertThat(ImportJobResponse.from(job).insertedRows()).isNull();

        job.start();
        job.complete(4, 3, 1, CONTENTS, NOW);
        var response = ImportJobResponse.from(job);
        assertThat(response.status()).isEqualTo("COMPLETED");
        assertThat(response.insertedRows()).isEqualTo(3);
        assertThat(response.duplicateRows()).isEqualTo(1);
        assertThat(response.sourceFormat()).isEqualTo(SourceFormat.FITNOTES);
        assertThat(response.firstSessionDate()).isEqualTo(LocalDate.of(2025, 3, 12));
        assertThat(response.lastSessionDate()).isEqualTo(LocalDate.of(2026, 11, 27));
    }
}
