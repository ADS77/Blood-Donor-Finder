package com.bd.blooddonorfinder.kafka.consumer;

import com.bd.blooddonorfinder.shared.config.kafka_config.DeadLetterConsumerConfig;
import com.bd.blooddonorfinder.shared.config.kafka_config.KafkaConsumerConfig;
import com.bd.blooddonorfinder.shared.exception.UnknownEventTypeException;
import com.bd.blooddonorfinder.shared.messaging.consumer.DeadLetterEventConsumer;
import com.bd.blooddonorfinder.shared.messaging.consumer.UserEventConsumer;
import com.bd.blooddonorfinder.shared.messaging.consumer.dispatch.KafkaEventDispatcher;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.registry.DefaultTopicNamingRegistry;
import com.bd.blooddonorfinder.shared.messaging.registry.KafkaTopicRegistry;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** The whole way on a real broker: main topic, quick retries, dead letters, slow retries. */
@SpringJUnitConfig(DeadLetterEventConsumerTest.KafkaSetup.class)
@EmbeddedKafka(partitions = 1, topics = {"user.registered.V2", "user.registered.dlq.V2"})
@DirtiesContext
@TestPropertySource(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "kafka.consumer.group-id=test",
        "kafka.topic.version=V2",
        "spring.kafka.consumer.poll.timeout=500",
        "spring.kafka.consumer.concurrency=1",
        "spring.kafka.consumer.max-retries=1",
        "spring.kafka.consumer.retry-interval-ms=10",
        "kafka.producer.max-publish-retries=1",
        "kafka.consumer.dlq.initial-wait=50ms",
        "kafka.consumer.dlq.max-wait=100ms",
        "kafka.consumer.dlq.give-up-after=30s"
})
class DeadLetterEventConsumerTest {

    private static final int WAIT_MS = 20_000;

    @MockitoBean
    private KafkaEventDispatcher dispatcher;
    @Autowired
    private GenericKafkaEventProducer producer;

    @Test
    void eventTheMainConsumerGaveUpOn_isHandledOnceTheOutageIsOver() {
        UserRegisteredEvent event = event();
        // Twice on the main topic, then twice more as a dead letter
        doThrow(outage()).doThrow(outage()).doThrow(outage()).doThrow(outage()).doNothing()
                .when(dispatcher).dispatch(sameAs(event));

        producer.publishEvent(event);

        verify(dispatcher, timeout(WAIT_MS).times(5)).dispatch(sameAs(event));
        verify(dispatcher, after(500).times(5)).dispatch(sameAs(event));
    }

    @Test
    void hopelessEvent_doesNotHoldUpTheNextOne() {
        UserRegisteredEvent hopeless = event();
        UserRegisteredEvent next = event();
        doThrow(new UnknownEventTypeException("nobody handles this")).when(dispatcher).dispatch(sameAs(hopeless));
        doNothing().when(dispatcher).dispatch(sameAs(next));

        producer.publishToDlqBlocking(hopeless, "test");
        producer.publishToDlqBlocking(next, "test");

        verify(dispatcher, timeout(WAIT_MS)).dispatch(sameAs(next));
        verify(dispatcher).dispatch(sameAs(hopeless));
    }

    private static RuntimeException outage() {
        return new IllegalStateException("search is down");
    }

    private static BaseEvent sameAs(BaseEvent expected) {
        return argThat(event -> event != null && expected.getEventId().equals(event.getEventId()));
    }

    private static UserRegisteredEvent event() {
        UserRegisteredEvent event = new UserRegisteredEvent();
        event.setUserId(UUID.randomUUID());
        event.setAggregateId(event.getUserId().toString());
        return event;
    }

    @Import({KafkaConsumerConfig.class, DeadLetterConsumerConfig.class, UserEventConsumer.class,
            DeadLetterEventConsumer.class, GenericKafkaEventProducer.class,
            KafkaTopicRegistry.class, DefaultTopicNamingRegistry.class})
    static class KafkaSetup {

        @Bean
        static org.springframework.context.support.PropertySourcesPlaceholderConfigurer placeholders() {
            return new org.springframework.context.support.PropertySourcesPlaceholderConfigurer();
        }

        @Bean
        static org.springframework.core.convert.ConversionService conversionService() {
            return org.springframework.boot.convert.ApplicationConversionService.getSharedInstance();
        }

        @Bean
        KafkaTemplate<String, BaseEvent> eventKafkaTemplate(@Value("${spring.kafka.bootstrap-servers}") String brokers) {
            return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                    ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, brokers,
                    ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                    ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class,
                    JsonSerializer.TYPE_MAPPINGS, KafkaTopics.buildTypeMappings())));
        }
    }
}
