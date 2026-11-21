package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when a user requests a GDPR data export.
 * Triggers an async job to compile all user data into a downloadable archive.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DataExportRequestedEvent extends BaseEvent {

    private UUID userId;
    private UUID requestId;
    private String requestIp;
    private Instant requestedAt;

    public DataExportRequestedEvent() {
        super(KafkaTopics.DATA_EXPORT_REQUESTED, "DataExportRequestedEvent");
    }

    public static DataExportRequestedEvent of(UUID userId, UUID requestId, String requestIp) {
        DataExportRequestedEvent event = new DataExportRequestedEvent();
        event.setUserId(userId);
        event.setRequestId(requestId);
        event.setRequestIp(requestIp);
        event.setRequestedAt(Instant.now());
        event.setAggregateId(userId.toString());
        return event;
    }
}
