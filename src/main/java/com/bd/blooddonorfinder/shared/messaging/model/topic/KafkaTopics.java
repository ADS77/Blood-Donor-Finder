package com.bd.blooddonorfinder.shared.messaging.model.topic;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.*;

import java.util.Arrays;
import java.util.stream.Collectors;

public enum KafkaTopics {
    USER_REGISTERED("user.registered", UserRegisteredEvent.class),
    USER_UPDATE("user.updated", UserUpdateEvent.class),
    USER_GEO_ENRICHED("user.geo.enriched", UserGeoEnrichedEvent.class),
    USER_LOCATION_UPDATED("user.location.updated", UserLocationUpdatedEvent.class),
    CHAT_MESSAGE_SENT("chat.message.sent", ChatMessageSentEvent.class),
    EMAIL_NOTIFICATION("email.notification", EmailNotificationEvent.class),
    PASSWORD_CHANGED("auth.password.changed", PasswordChangedEvent.class),
    SESSION_CREATED("auth.session.created", SessionCreatedEvent.class),
    OAUTH2_LOGIN("auth.oauth2.login", OAuth2LoginEvent.class),
    SESSION_REVOKED("auth.session.revoked", SessionRevokedEvent.class),
    USER_BLOCKED("user.blocked", UserBlockedEvent.class),
    DATA_EXPORT_REQUESTED("user.data-export.requested", DataExportRequestedEvent.class),
    SELF_REPORTED_DONATION_ADDED("donation.self-reported.added", SelfReportedDonationAddedEvent.class),

    // Phase 4: Invitations + Chat Sharing events
    INVITATION_SENT("request.invitation.sent", InvitationSentEvent.class),
    INVITATION_ACCEPTED("request.invitation.accepted", InvitationAcceptedEvent.class),
    INVITATION_DECLINED("request.invitation.declined", InvitationDeclinedEvent.class),
    DONOR_QUESTION_ASKED("request.donor-question.asked", DonorQuestionAskedEvent.class),
    DONOR_QUESTION_ANSWERED("request.donor-question.answered", DonorQuestionAnsweredEvent.class),
    REQUEST_SCHEDULED("request.scheduled", RequestScheduledEvent.class),
    LOCATION_SHARED("chat.location.shared", LocationSharedEvent.class),
    LIVE_LOCATION_UPDATED("chat.live-location.updated", LiveLocationUpdatedEvent.class),
    CONTACT_SHARED("chat.contact.shared", ContactSharedEvent.class),
    CHAT_REPORTED("chat.reported", ChatReportedEvent.class);

    private final String topicName;
    private final Class<? extends BaseEvent> eventClass;

    KafkaTopics(String topicName, Class<? extends BaseEvent> eventClass) {
        this.topicName = topicName;
        this.eventClass = eventClass;
    }

    public String getTopicName() {
        return topicName;
    }

    public static String buildTypeMappings() {
        return Arrays.stream(values())
                .map(t -> t.name() + ":" + t.eventClass.getName())
                .collect(Collectors.joining(","));
    }
}
