package com.bd.blooddonorfinder.shared.messaging.consumer.dispatch;

import com.bd.blooddonorfinder.shared.exception.UnknownEventTypeException;
import com.bd.blooddonorfinder.shared.messaging.consumer.event_handlers.KafkaEventHandler;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.registry.KafkaEventHandlerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class KafkaEventDispatcher {
    private final KafkaEventHandlerRegistry eventHandlerRegistry;

    public KafkaEventDispatcher(KafkaEventHandlerRegistry eventHandlerRegistry) {
        this.eventHandlerRegistry = eventHandlerRegistry;
    }

    public void dispatch(BaseEvent event){
        KafkaEventHandler<BaseEvent> handler = (KafkaEventHandler<BaseEvent>) eventHandlerRegistry
                .resolve(event.getTopicName())
                .orElseThrow(()-> new UnknownEventTypeException(event.getTopicName()));

        log.debug("Dispatching eventId={} to handler={}", event.getEventId(), handler.eventClass());
        handler.handle(event);
    }
}
