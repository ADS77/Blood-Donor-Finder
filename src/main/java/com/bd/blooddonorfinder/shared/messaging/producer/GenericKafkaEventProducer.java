package com.bd.blooddonorfinder.shared.messaging.producer;

import com.bd.blooddonorfinder.shared.exception.KafkaPublishException;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.registry.KafkaTopicRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@Slf4j
public class GenericKafkaEventProducer {

    private final KafkaTemplate<String, BaseEvent> kafkaTemplate;
    private final KafkaTopicRegistry topicRegistry;
    @Value("${kafka.producer.max-publish-retries}")
    private int maxPublishRetries;

    /** Multiplied by the attempt number. */
    @Value("${kafka.producer.publish-retry-delay-ms:2000}")
    private long publishRetryDelayMs;

    @Value("${kafka.producer.publish-timeout-ms:10000}")
    private long publishTimeoutMs;

    public GenericKafkaEventProducer(@Qualifier("eventKafkaTemplate") KafkaTemplate<String, BaseEvent> kafkaTemplate,
                                     KafkaTopicRegistry kafkaTopicRegistry){
        this.kafkaTemplate = kafkaTemplate;
        this.topicRegistry = kafkaTopicRegistry;
    }

    public <T extends BaseEvent > void publishEvent(T event){
        String topic = topicRegistry.getMainTopicToPublishEvent(event.getTopicName());
        sendToMain(topic, event);
    }

    /**
     * Publishes an event and waits for the broker acknowledgement.
     *
     * <p>The transactional outbox relay must only mark a row PUBLISHED after
     * Kafka has durably accepted it. Unlike {@link #publishEvent(BaseEvent)},
     * which is fire-and-forget, this method surfaces broker failures to the
     * caller so it can apply retry/backoff semantics.</p>
     *
     * @throws KafkaPublishException when the send fails or times out
     */
    public <T extends BaseEvent> void publishEventBlocking(T event) {
        String topic = topicRegistry.getMainTopicToPublishEvent(event.getTopicName());
        try {
            var result = kafkaTemplate.send(topic, event.getAggregateId(), event)
                    .get(publishTimeoutMs, TimeUnit.MILLISECONDS);
            var metadata = result.getRecordMetadata();
            log.info("Event acknowledged by Kafka: eventId={}, topic={}, partition={}, offset={}",
                    event.getEventId(), metadata.topic(), metadata.partition(), metadata.offset());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new KafkaPublishException(
                    "Interrupted while publishing event " + event.getEventId(), e);
        } catch (ExecutionException | TimeoutException e) {
            throw new KafkaPublishException(
                    "Failed to publish event " + event.getEventId(), e);
        } catch (RuntimeException e) {
            throw new KafkaPublishException(
                    "Failed to publish event " + event.getEventId(), e);
        }
    }

    private <T extends BaseEvent> void sendToMain(String topic, T event) {
        log.info("Publishing event to kafka:eventId={}, aggregateId={}, topic={}",
                 event.getEventId(), event.getAggregateId(), topic);
        send(topic, event).whenComplete((result, ex) -> {
            if (ex == null) {
                var md = result.getRecordMetadata();
                log.info("Event published: eventId={}, topic={}, partition={}, offset={}",
                        event.getEventId(), md.topic(), md.partition(), md.offset());
            } else {
                retryOrDeadLetter(topic, event, ex);
            }
        });
    }

    private <T extends BaseEvent> void retryOrDeadLetter(String topic, T event, Throwable cause) {
        if (event.getRetryCount() >= maxPublishRetries) {
            publishToDlq(event, cause.getMessage());
            return;
        }
        event.incrementRetryCount();
        log.warn("Publish failed, retrying: eventId={}, retryCount={}, topic={}",
                event.getEventId(), event.getRetryCount(), topic, cause);
        // Never on Kafka's own thread: send() can block it while it waits for metadata.
        CompletableFuture.delayedExecutor(publishRetryDelayMs * event.getRetryCount(), TimeUnit.MILLISECONDS)
                .execute(() -> sendToMain(topic, event));
    }

    private <T extends BaseEvent> void publishToDlq(T event, String errorMessage) {
        String dlqTopic = topicRegistry.getDlqTopicToPublishEvent(event.getTopicName());

        log.error("Publishing to DLQ: eventId={}, eventType={}, error={}, topic={}",
                event.getEventId(), event.getTopicName(), errorMessage, dlqTopic);

        send(dlqTopic, event).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Event lost, the DLQ is unreachable too: eventId={}, topic={}",
                        event.getEventId(), dlqTopic, ex);
            }
        });
    }

    /** Reports every failure through the future, also the ones Kafka throws at once. */
    private <T extends BaseEvent> CompletableFuture<SendResult<String, BaseEvent>> send(String topic, T event) {
        try {
            return kafkaTemplate.send(topic, event.getAggregateId(), event);
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    /**
     * Dead-letters an event and waits for the broker acknowledgement. Used by
     * the consumer error handler so a poison message is not silently dropped
     * when the DLQ is temporarily unavailable.
     */
    public <T extends BaseEvent> void publishToDlqBlocking(T event, String errorMessage) {
        String dlqTopic = topicRegistry.getDlqTopicToPublishEvent(event.getTopicName());
        try {
            kafkaTemplate.send(dlqTopic, event.getAggregateId(), event)
                    .get(publishTimeoutMs, TimeUnit.MILLISECONDS);
            log.error("Event dead-lettered: eventId={}, eventType={}, topic={}, error={}",
                    event.getEventId(), event.getEventType(), dlqTopic, errorMessage);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new KafkaPublishException(
                    "Interrupted while dead-lettering event " + event.getEventId(), e);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            throw new KafkaPublishException(
                    "Failed to dead-letter event " + event.getEventId(), e);
        }
    }

}
