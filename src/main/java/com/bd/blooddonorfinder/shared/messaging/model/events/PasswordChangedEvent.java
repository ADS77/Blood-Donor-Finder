package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@ToString(callSuper = true)
public class PasswordChangedEvent extends BaseEvent {
    private UUID userId;
    private String ipAddress;
    private String userAgent;
    private Instant changedAt;
    private String changeMethod; // "RESET" or "UPDATE"

    public PasswordChangedEvent() {
        super(KafkaTopics.PASSWORD_CHANGED, "PasswordChangedEvent");
    }

    public static PasswordChangedEvent of(UUID userId, String ipAddress, String userAgent, String changeMethod) {
        PasswordChangedEvent event = new PasswordChangedEvent();
        event.setUserId(userId);
        event.setIpAddress(ipAddress);
        event.setUserAgent(userAgent);
        event.setChangeMethod(changeMethod);
        event.setChangedAt(Instant.now());
        event.setAggregateId(userId.toString());
        return event;
    }
}
