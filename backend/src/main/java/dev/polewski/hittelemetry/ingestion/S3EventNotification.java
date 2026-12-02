package dev.polewski.hittelemetry.ingestion;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Minimal view of an S3 event notification delivered via SQS. {@code s3:TestEvent} messages (sent
 * when the notification is configured) have no {@code Records} and yield no keys.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record S3EventNotification(@JsonProperty("Records") @Nullable List<EventRecord> records) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EventRecord(@Nullable String eventName, @Nullable S3Entity s3) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record S3Entity(@Nullable S3Object object) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record S3Object(@Nullable String key) {}

    /** URL-decoded keys of {@code ObjectCreated:*} records (S3 form-encodes keys in events). */
    List<String> createdObjectKeys() {
        if (records == null) {
            return List.of();
        }
        return records.stream()
                .filter(r -> r.eventName() != null && r.eventName().startsWith("ObjectCreated:"))
                .map(r -> r.s3() == null || r.s3().object() == null ? null : r.s3().object().key())
                .filter(key -> key != null && !key.isBlank())
                .map(key -> URLDecoder.decode(key, StandardCharsets.UTF_8))
                .toList();
    }
}
