package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.UUID;

/**
 * Published when a user shares their phone number in a chat (irreversible action).
 * Consumed to send notification to recipient and log for audit purposes.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class ContactSharedEvent extends BaseEvent {
    private UUID chatId;
    private UUID messageId;
    private UUID senderId;
    private String senderName;
    private UUID recipientId;
    private String phoneNumber;

    public ContactSharedEvent() {
        super(KafkaTopics.CONTACT_SHARED, "ContactSharedEvent");
    }

    public static ContactSharedEvent of(UUID chatId, UUID messageId, UUID senderId,
                                       String senderName, UUID recipientId, String phoneNumber) {
        ContactSharedEvent event = new ContactSharedEvent();
        event.setChatId(chatId);
        event.setMessageId(messageId);
        event.setSenderId(senderId);
        event.setSenderName(senderName);
        event.setRecipientId(recipientId);
        event.setPhoneNumber(phoneNumber);
        event.setAggregateId(String.valueOf(chatId));
        return event;
    }
}
