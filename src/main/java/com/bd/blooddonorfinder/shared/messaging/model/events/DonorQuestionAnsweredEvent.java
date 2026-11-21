package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.UUID;

/**
 * Published when a requester answers a donor's question about an invitation.
 * Consumed to notify the donor that their question has been answered.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class DonorQuestionAnsweredEvent extends BaseEvent {
    private UUID questionId;
    private UUID invitationId;
    private UUID requestId;
    private UUID requesterId;
    private String requesterName;
    private UUID donorId;
    private String answer;

    public DonorQuestionAnsweredEvent() {
        super(KafkaTopics.DONOR_QUESTION_ANSWERED, "DonorQuestionAnsweredEvent");
    }

    public static DonorQuestionAnsweredEvent of(UUID questionId, UUID invitationId, UUID requestId,
                                                UUID requesterId, String requesterName, UUID donorId, String answer) {
        DonorQuestionAnsweredEvent event = new DonorQuestionAnsweredEvent();
        event.setQuestionId(questionId);
        event.setInvitationId(invitationId);
        event.setRequestId(requestId);
        event.setRequesterId(requesterId);
        event.setRequesterName(requesterName);
        event.setDonorId(donorId);
        event.setAnswer(answer);
        event.setAggregateId(String.valueOf(invitationId));
        return event;
    }
}
