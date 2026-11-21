package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.UUID;

/**
 * Published when a donor declines a blood donation invitation.
 * Consumed to notify the requester and potentially suggest alternative donors.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class InvitationDeclinedEvent extends BaseEvent {
    private UUID invitationId;
    private UUID requestId;
    private UUID donorId;
    private String donorName;
    private UUID requesterId;
    private String declineReason;

    public InvitationDeclinedEvent() {
        super(KafkaTopics.INVITATION_DECLINED, "InvitationDeclinedEvent");
    }

    public static InvitationDeclinedEvent of(UUID invitationId, UUID requestId,
                                             UUID donorId, String donorName,
                                             UUID requesterId, String declineReason) {
        InvitationDeclinedEvent event = new InvitationDeclinedEvent();
        event.setInvitationId(invitationId);
        event.setRequestId(requestId);
        event.setDonorId(donorId);
        event.setDonorName(donorName);
        event.setRequesterId(requesterId);
        event.setDeclineReason(declineReason);
        event.setAggregateId(String.valueOf(invitationId));
        return event;
    }
}
