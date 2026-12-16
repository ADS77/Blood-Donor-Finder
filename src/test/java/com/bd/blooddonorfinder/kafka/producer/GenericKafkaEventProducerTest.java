package com.bd.blooddonorfinder.kafka.producer;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.registry.KafkaTopicRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenericKafkaEventProducerTest {

    private static final long WAIT_MS = 5000;

    @Mock
    private KafkaTemplate<String, BaseEvent> kafkaTemplate;
    @Mock
    private KafkaTopicRegistry topicRegistry;

    private GenericKafkaEventProducer producer;
    private final BaseEvent event = new BaseEvent(KafkaTopics.USER_REGISTERED, "test") {
    };

    @BeforeEach
    void setUp() {
        producer = new GenericKafkaEventProducer(kafkaTemplate, topicRegistry);
        ReflectionTestUtils.setField(producer, "maxPublishRetries", 2);
        ReflectionTestUtils.setField(producer, "publishRetryDelayMs", 1L);
        when(topicRegistry.getMainTopicToPublishEvent(any())).thenReturn("main");
        when(topicRegistry.getDlqTopicToPublishEvent(any())).thenReturn("dlq");
        when(kafkaTemplate.send(eq("dlq"), any(), any())).thenReturn(new CompletableFuture<>());
    }

    @Test
    void publishEvent_retriesTheMainTopicBeforeTheDeadLetterTopic() {
        when(kafkaTemplate.send(eq("main"), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")))
                .thenThrow(new IllegalStateException("no metadata"));

        producer.publishEvent(event);

        verify(kafkaTemplate, timeout(WAIT_MS)).send(eq("dlq"), any(), eq(event));
        verify(kafkaTemplate, timeout(WAIT_MS).times(3)).send(eq("main"), any(), eq(event));
    }
}
