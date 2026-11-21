package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Published when a user shares their static location (pin) in a chat.
 * Consumed to send push notification to the recipient.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class LocationSharedEvent extends BaseEvent {
    private UUID chatId;
    private UUID messageId;
    private UUID senderId;
    private UUID recipientId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String locationName;

    public LocationSharedEvent() {
        super(KafkaTopics.LOCATION_SHARED, "LocationSharedEvent");
    }

    public static LocationSharedEvent of(UUID chatId, UUID messageId, UUID senderId, UUID recipientId,
                                        BigDecimal latitude, BigDecimal longitude, String locationName) {
        LocationSharedEvent event = new LocationSharedEvent();
        event.setChatId(chatId);
        event.setMessageId(messageId);
        event.setSenderId(senderId);
        event.setRecipientId(recipientId);
        event.setLatitude(latitude);
        event.setLongitude(longitude);
        event.setLocationName(locationName);
        event.setAggregateId(String.valueOf(chatId));
        return event;
    }
}
