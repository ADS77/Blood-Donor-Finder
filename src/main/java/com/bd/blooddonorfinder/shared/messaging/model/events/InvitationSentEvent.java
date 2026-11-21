package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Published when a requester sends blood donation invitations to specific donors.
 * Consumed to send push notifications and emails to invited donors.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class InvitationSentEvent extends BaseEvent {
    private UUID requestId;
    private UUID requesterId;
    private String requesterName;
    private List<UUID> donorIds;
    private String bloodGroup;
    private String message;
    private Instant expiresAt;

    public InvitationSentEvent() {
        super(KafkaTopics.INVITATION_SENT, "InvitationSentEvent");
    }

    public static InvitationSentEvent of(UUID requestId, UUID requesterId, String requesterName,
                                         List<UUID> donorIds, String bloodGroup, String message, Instant expiresAt) {
        InvitationSentEvent event = new InvitationSentEvent();
        event.setRequestId(requestId);
        event.setRequesterId(requesterId);
        event.setRequesterName(requesterName);
        event.setDonorIds(donorIds);
        event.setBloodGroup(bloodGroup);
        event.setMessage(message);
        event.setExpiresAt(expiresAt);
        event.setAggregateId(String.valueOf(requestId));
        return event;
    }
}
