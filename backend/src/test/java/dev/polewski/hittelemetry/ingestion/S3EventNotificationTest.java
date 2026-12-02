package dev.polewski.hittelemetry.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class S3EventNotificationTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void extractsDecodedKeysOfCreatedObjects() {
        var payload = """
                {"Records":[
                  {"eventVersion":"2.1","eventSource":"aws:s3","eventName":"ObjectCreated:Put",
                   "s3":{"bucket":{"name":"hit-telemetry-imports"},
                         "object":{"key":"imports/u1/my+history%282%29.csv","size":120}}},
                  {"eventName":"ObjectRemoved:Delete","s3":{"object":{"key":"imports/u1/old.csv"}}}
                ]}""";

        var notification = jsonMapper.readValue(payload, S3EventNotification.class);

        assertThat(notification.createdObjectKeys()).containsExactly("imports/u1/my history(2).csv");
    }

    @Test
    void testEventHasNoKeys() {
        var payload = """
                {"Service":"Amazon S3","Event":"s3:TestEvent","Bucket":"hit-telemetry-imports"}""";

        assertThat(jsonMapper.readValue(payload, S3EventNotification.class).createdObjectKeys()).isEmpty();
    }
}
