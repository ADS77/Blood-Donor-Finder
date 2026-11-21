package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@ToString(callSuper = true)
public class SessionRevokedEvent extends BaseEvent {
    private UUID userId;
    private UUID sessionId;
    private String jti;
    private String revokeReason; // "USER_LOGOUT", "ADMIN_REVOKE", "LOGOUT_ALL", "PASSWORD_CHANGED"
    private Instant revokedAt;

    public SessionRevokedEvent() {
        super(KafkaTopics.SESSION_REVOKED, "SessionRevokedEvent");
    }

    public static SessionRevokedEvent of(UUID userId, UUID sessionId, String jti, String revokeReason) {
        SessionRevokedEvent event = new SessionRevokedEvent();
        event.setUserId(userId);
        event.setSessionId(sessionId);
        event.setJti(jti);
        event.setRevokeReason(revokeReason);
        event.setRevokedAt(Instant.now());
        event.setAggregateId(userId.toString());
        return event;
    }
}
