package com.bd.blooddonorfinder.shared.messaging.consumer;

import com.bd.blooddonorfinder.shared.messaging.consumer.dispatch.KafkaEventDispatcher;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Second chance for events the main consumers gave up on after a few seconds,
 * usually because Elasticsearch or the database was down. Retries slowly, see
 * {@code DeadLetterConsumerConfig}; the main topics keep flowing meanwhile.
 *
 * <p>Only events that are safe to repeat late are listed. Emails have their
 * own outbox, and a chat push is pointless hours later: the message itself is
 * already saved.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DeadLetterEventConsumer {

    private final KafkaEventDispatcher eventDispatcher;

    @KafkaListener(
            id = "deadLetterEvents",
            idIsGroup = false,
            topics = {
                    "user.registered.dlq.${kafka.topic.version}",
                    "user.geo.enriched.dlq.${kafka.topic.version}",
                    "user.location.updated.dlq.${kafka.topic.version}"
            },
            groupId = "${kafka.consumer.group-id}-dlq",
            containerFactory = "deadLetterListenerContainerFactory"
    )
    public void onDeadLetter(BaseEvent event, Acknowledgment ack) {
        eventDispatcher.dispatch(event);
        ack.acknowledge();
        log.info("Recovered dead-lettered event: eventId={}, type={}, aggregateId={}",
                event.getEventId(), event.getEventType(), event.getAggregateId());
    }
}
