package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.UUID;

/**
 * Published when a user reports inappropriate chat conversation.
 * Consumed to notify admin moderators and potentially flag/suspend accounts.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class ChatReportedEvent extends BaseEvent {
    private UUID reportId;
    private UUID chatId;
    private UUID reporterId;
    private String reporterName;
    private UUID reportedUserId;
    private String reportedUserName;
    private String reason;
    private String description;

    public ChatReportedEvent() {
        super(KafkaTopics.CHAT_REPORTED, "ChatReportedEvent");
    }

    public static ChatReportedEvent of(UUID reportId, UUID chatId, UUID reporterId, String reporterName,
                                      UUID reportedUserId, String reportedUserName, String reason, String description) {
        ChatReportedEvent event = new ChatReportedEvent();
        event.setReportId(reportId);
        event.setChatId(chatId);
        event.setReporterId(reporterId);
        event.setReporterName(reporterName);
        event.setReportedUserId(reportedUserId);
        event.setReportedUserName(reportedUserName);
        event.setReason(reason);
        event.setDescription(description);
        event.setAggregateId(String.valueOf(reportId));
        return event;
    }
}
