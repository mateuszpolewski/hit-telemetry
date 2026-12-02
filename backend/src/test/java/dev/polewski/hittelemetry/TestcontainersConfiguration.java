package dev.polewski.hittelemetry;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Real PostgreSQL 17 and LocalStack (S3 + SQS/DLQ) for integration tests. LocalStack is provisioned
 * with the same init script used by docker-compose, so tests exercise the exact local topology.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** Must match the region the init script provisions queues in; LocalStack SQS is region-scoped. */
    private static final String REGION = "eu-central-1";
    private static final Path LOCALSTACK_INIT_SCRIPT = Path.of("..", "localstack", "init", "ready.d", "01-init-aws.sh");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:17.12-alpine"));
    }

    @Bean
    @ServiceConnection
    LocalStackContainer localStackContainer() {
        var container = new LocalStackContainer(DockerImageName.parse("localstack/localstack:4.14"))
                .withServices("s3", "sqs")
                .withEnv("AWS_DEFAULT_REGION", REGION)
                // Read by LocalStackContainer#getRegion, which feeds the @ServiceConnection region.
                .withEnv("DEFAULT_REGION", REGION)
                .withCopyFileToContainer(
                        MountableFile.forHostPath(LOCALSTACK_INIT_SCRIPT, 0755),
                        "/etc/localstack/init/ready.d/01-init-aws.sh")
                // The bucket notification is the init script's last step: once present, everything exists.
                .waitingFor(Wait.forSuccessfulCommand(
                                "awslocal s3api get-bucket-notification-configuration --bucket hit-telemetry-imports"
                                        + " | grep -q QueueConfigurations")
                        .withStartupTimeout(Duration.ofMinutes(2)));
        var authToken = System.getenv("LOCALSTACK_AUTH_TOKEN");
        if (authToken != null && !authToken.isBlank()) {
            container.withEnv("LOCALSTACK_AUTH_TOKEN", authToken);
        }
        return container;
    }
}
