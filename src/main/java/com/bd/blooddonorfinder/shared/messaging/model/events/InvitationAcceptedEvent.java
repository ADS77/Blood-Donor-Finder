package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.UUID;

/**
 * Published when a donor accepts a blood donation invitation.
 * Consumed to notify the requester and potentially create a chat channel.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class InvitationAcceptedEvent extends BaseEvent {
    private UUID invitationId;
    private UUID requestId;
    private UUID donorId;
    private String donorName;
    private UUID requesterId;

    public InvitationAcceptedEvent() {
        super(KafkaTopics.INVITATION_ACCEPTED, "InvitationAcceptedEvent");
    }

    public static InvitationAcceptedEvent of(UUID invitationId, UUID requestId,
                                             UUID donorId, String donorName, UUID requesterId) {
        InvitationAcceptedEvent event = new InvitationAcceptedEvent();
        event.setInvitationId(invitationId);
        event.setRequestId(requestId);
        event.setDonorId(donorId);
        event.setDonorName(donorName);
        event.setRequesterId(requesterId);
        event.setAggregateId(String.valueOf(invitationId));
        return event;
    }
}
