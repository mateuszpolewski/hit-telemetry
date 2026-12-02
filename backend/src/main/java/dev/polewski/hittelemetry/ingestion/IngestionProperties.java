package dev.polewski.hittelemetry.ingestion;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * S3/SQS wiring for CSV imports.
 *
 * @param bucket bucket receiving pre-signed uploads
 * @param keyPrefix object key prefix watched by the S3 -> SQS notification
 * @param queue SQS queue receiving {@code s3:ObjectCreated:*} events
 * @param uploadUrlTtl validity of generated pre-signed PUT URLs
 * @param maxFileSize uploads larger than this fail the import without being parsed
 * @param maxReceiveCount the queue's redrive {@code maxReceiveCount}; on the last attempt a failing
 *     job is marked FAILED before the message moves to the DLQ
 */
@Validated
@ConfigurationProperties("hit.ingestion")
public record IngestionProperties(
        @NotBlank String bucket,
        @NotBlank String keyPrefix,
        @NotBlank String queue,
        @NotNull Duration uploadUrlTtl,
        @NotNull DataSize maxFileSize,
        @Min(1) int maxReceiveCount) {}
