package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when a user blocks another user.
 * Downstream systems may use this to filter search results,
 * hide profiles, or prevent chat messages.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserBlockedEvent extends BaseEvent {

    private UUID blockerUserId;
    private UUID blockedUserId;
    private String reason;
    private Instant blockedAt;

    public UserBlockedEvent() {
        super(KafkaTopics.USER_BLOCKED, "UserBlockedEvent");
    }

    public static UserBlockedEvent of(UUID blockerUserId, UUID blockedUserId, String reason) {
        UserBlockedEvent event = new UserBlockedEvent();
        event.setBlockerUserId(blockerUserId);
        event.setBlockedUserId(blockedUserId);
        event.setReason(reason);
        event.setBlockedAt(Instant.now());
        event.setAggregateId(blockerUserId.toString());
        return event;
    }
}
