package dev.polewski.hittelemetry.ingestion;

import io.awspring.cloud.sqs.annotation.SqsListener;
import io.awspring.cloud.sqs.listener.SqsHeaders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumes S3 {@code ObjectCreated} notifications. Returning normally acknowledges (deletes) the
 * message; throwing leaves it for redelivery and, after {@code maxReceiveCount} attempts, the DLQ.
 */
@Component
class ImportQueueListener {

    private static final Logger log = LoggerFactory.getLogger(ImportQueueListener.class);

    private final ImportProcessor processor;
    private final IngestionProperties properties;
    private final JsonMapper jsonMapper;

    ImportQueueListener(ImportProcessor processor, IngestionProperties properties, JsonMapper jsonMapper) {
        this.processor = processor;
        this.properties = properties;
        this.jsonMapper = jsonMapper;
    }

    @SqsListener("${hit.ingestion.queue}")
    void onMessage(Message<String> message) {
        S3EventNotification notification;
        try {
            notification = jsonMapper.readValue(message.getPayload(), S3EventNotification.class);
        } catch (JacksonException e) {
            log.warn("Discarding unparseable import queue message {}", message.getHeaders().getId(), e);
            return;
        }

        int receiveCount = receiveCount(message);
        for (var key : notification.createdObjectKeys()) {
            if (key.startsWith(properties.keyPrefix())) {
                processor.process(key, receiveCount);
            } else {
                log.warn("Ignoring object {} outside import prefix {}", key, properties.keyPrefix());
            }
        }
    }

    private static int receiveCount(Message<String> message) {
        var header = message.getHeaders().get(SqsHeaders.MessageSystemAttributes.SQS_APPROXIMATE_RECEIVE_COUNT);
        if (header == null) {
            return 1;
        }
        try {
            return Integer.parseInt(header.toString());
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
