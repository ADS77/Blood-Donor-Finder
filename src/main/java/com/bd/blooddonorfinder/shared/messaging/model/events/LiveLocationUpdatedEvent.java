package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published when a user's live location is updated during an active tracking session.
 * Consumed to push real-time location updates to the recipient via WebSocket.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class LiveLocationUpdatedEvent extends BaseEvent {
    private UUID sessionId;
    private UUID chatId;
    private UUID senderId;
    private UUID recipientId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private Instant timestamp;
    private Boolean isActive;

    public LiveLocationUpdatedEvent() {
        super(KafkaTopics.LIVE_LOCATION_UPDATED, "LiveLocationUpdatedEvent");
    }

    public static LiveLocationUpdatedEvent of(UUID sessionId, UUID chatId, UUID senderId, UUID recipientId,
                                              BigDecimal latitude, BigDecimal longitude, Instant timestamp, Boolean isActive) {
        LiveLocationUpdatedEvent event = new LiveLocationUpdatedEvent();
        event.setSessionId(sessionId);
        event.setChatId(chatId);
        event.setSenderId(senderId);
        event.setRecipientId(recipientId);
        event.setLatitude(latitude);
        event.setLongitude(longitude);
        event.setTimestamp(timestamp);
        event.setIsActive(isActive);
        event.setAggregateId(String.valueOf(sessionId));
        return event;
    }
}
