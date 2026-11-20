package com.bd.blooddonorfinder.shared.messaging.model.topic;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.ChatMessageSentEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.EmailNotificationEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserGeoEnrichedEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserLocationUpdatedEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserUpdateEvent;

import java.util.Arrays;
import java.util.stream.Collectors;

public enum KafkaTopics {
    USER_REGISTERED("user.registered", UserRegisteredEvent.class),
    USER_UPDATE("user.updated", UserUpdateEvent.class),
    USER_GEO_ENRICHED("user.geo.enriched", UserGeoEnrichedEvent.class),
    USER_LOCATION_UPDATED("user.location.updated", UserLocationUpdatedEvent.class),
    CHAT_MESSAGE_SENT("chat.message.sent", ChatMessageSentEvent.class),
    EMAIL_NOTIFICATION("email.notification", EmailNotificationEvent.class);

    private final String topicName;
    private final Class<? extends BaseEvent> eventClass;

    KafkaTopics(String topicName, Class<? extends BaseEvent> eventClass) {
        this.topicName = topicName;
        this.eventClass = eventClass;
    }

    public String getTopicName() {
        return topicName;
    }

    public static String buildTypeMappings() {
        return Arrays.stream(values())
                .map(t -> t.name() + ":" + t.eventClass.getName())
                .collect(Collectors.joining(","));
    }
}
