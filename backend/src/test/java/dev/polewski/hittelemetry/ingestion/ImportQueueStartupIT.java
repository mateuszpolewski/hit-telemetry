package dev.polewski.hittelemetry.ingestion;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.polewski.hittelemetry.HitTelemetryApplication;
import dev.polewski.hittelemetry.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * A worker pointed at a queue that does not exist (wrong name, wrong region, missing IAM permission)
 * must refuse to start. Creating the queue on the fly would leave it polling an empty queue forever
 * while uploads pile up in the real one.
 */
class ImportQueueStartupIT {

    @Test
    void refusesToStartWhenTheImportQueueDoesNotExist() {
        var application = new SpringApplicationBuilder(HitTelemetryApplication.class, TestcontainersConfiguration.class)
                .profiles("dev", "it");

        // Command-line arguments, unlike builder default properties, override application.yml.
        assertThatThrownBy(() -> application.run("--server.port=0", "--hit.ingestion.queue=hit-telemetry-missing-queue"))
                .hasStackTraceContaining("hit-telemetry-missing-queue");
    }
}
