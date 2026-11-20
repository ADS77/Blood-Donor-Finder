package com.bd.blooddonorfinder.shared.messaging.consumer.event_handlers;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
public interface KafkaEventHandler <T extends BaseEvent>{
    String topicName();
    Class<T> eventClass();
    void  handle(T event);
}
