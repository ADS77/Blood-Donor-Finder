package com.bd.blooddonorfinder.shared.config.kafka_config;

import com.bd.blooddonorfinder.shared.exception.UnknownEventTypeException;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

import java.time.Duration;

/**
 * Slow retries for dead-lettered events: waits grow from {@code initial-wait}
 * to {@code max-wait}, and an event is given up after {@code give-up-after}.
 */
@Configuration
@Slf4j
public class DeadLetterConsumerConfig {

    private static final double WAIT_MULTIPLIER = 2.0;

    /** The consumer sleeps this long between polls, so it must stay below Kafka's five-minute poll limit. */
    @Value("${kafka.consumer.dlq.max-wait:3m}")
    private Duration maxWait;

    @Value("${kafka.consumer.dlq.initial-wait:30s}")
    private Duration initialWait;

    @Value("${kafka.consumer.dlq.give-up-after:6h}")
    private Duration giveUpAfter;

    @Bean
    public DefaultErrorHandler deadLetterErrorHandler() {
        ExponentialBackOff waits = new ExponentialBackOff(initialWait.toMillis(), WAIT_MULTIPLIER);
        waits.setMaxInterval(maxWait.toMillis());
        waits.setMaxElapsedTime(giveUpAfter.toMillis());
        DefaultErrorHandler handler = new DefaultErrorHandler(DeadLetterConsumerConfig::giveUp, waits);
        // Waiting cannot fix these, and would hold up the events behind them
        handler.addNotRetryableExceptions(UnknownEventTypeException.class,
                NullPointerException.class, IllegalArgumentException.class);
        return handler;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, BaseEvent> deadLetterListenerContainerFactory(
            ConsumerFactory<String, BaseEvent> consumerFactory,
            DefaultErrorHandler deadLetterErrorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, BaseEvent> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(1);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.setCommonErrorHandler(deadLetterErrorHandler);
        return factory;
    }

    /** The last trace of the event, with what is needed to find it in the topic again. */
    private static void giveUp(ConsumerRecord<?, ?> failed, Exception cause) {
        log.error("Gave up on dead-lettered event: topic={}, partition={}, offset={}, aggregateId={}",
                failed.topic(), failed.partition(), failed.offset(), failed.key(), cause);
    }
}
