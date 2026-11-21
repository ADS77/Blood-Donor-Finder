package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when a requester schedules a specific time and location for donation.
 * Consumed to send calendar reminders to both requester and donor.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class RequestScheduledEvent extends BaseEvent {
    private UUID requestId;
    private UUID requesterId;
    private UUID donorId;
    private Instant scheduledTime;
    private String location;
    private String notes;

    public RequestScheduledEvent() {
        super(KafkaTopics.REQUEST_SCHEDULED, "RequestScheduledEvent");
    }

    public static RequestScheduledEvent of(UUID requestId, UUID requesterId, UUID donorId,
                                          Instant scheduledTime, String location, String notes) {
        RequestScheduledEvent event = new RequestScheduledEvent();
        event.setRequestId(requestId);
        event.setRequesterId(requesterId);
        event.setDonorId(donorId);
        event.setScheduledTime(scheduledTime);
        event.setLocation(location);
        event.setNotes(notes);
        event.setAggregateId(String.valueOf(requestId));
        return event;
    }
}
