package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.UUID;

/**
 * Published when a donor asks a question before accepting an invitation.
 * Consumed to notify the requester that the donor needs clarification.
 */
@Getter
@Setter
@ToString(callSuper = true)
public class DonorQuestionAskedEvent extends BaseEvent {
    private UUID questionId;
    private UUID invitationId;
    private UUID requestId;
    private UUID donorId;
    private String donorName;
    private UUID requesterId;
    private String question;

    public DonorQuestionAskedEvent() {
        super(KafkaTopics.DONOR_QUESTION_ASKED, "DonorQuestionAskedEvent");
    }

    public static DonorQuestionAskedEvent of(UUID questionId, UUID invitationId, UUID requestId,
                                             UUID donorId, String donorName, UUID requesterId, String question) {
        DonorQuestionAskedEvent event = new DonorQuestionAskedEvent();
        event.setQuestionId(questionId);
        event.setInvitationId(invitationId);
        event.setRequestId(requestId);
        event.setDonorId(donorId);
        event.setDonorName(donorName);
        event.setRequesterId(requesterId);
        event.setQuestion(question);
        event.setAggregateId(String.valueOf(invitationId));
        return event;
    }
}
