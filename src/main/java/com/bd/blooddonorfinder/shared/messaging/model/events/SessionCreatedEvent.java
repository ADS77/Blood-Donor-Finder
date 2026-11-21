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
public class SessionCreatedEvent extends BaseEvent {
    private UUID userId;
    private UUID sessionId;
    private String jti;
    private String deviceName;
    private String deviceType;
    private String ipAddress;
    private String userAgent;
    private String locationCity;
    private String locationCountry;
    private Instant expiresAt;
    private Instant createdAt;

    public SessionCreatedEvent() {
        super(KafkaTopics.SESSION_CREATED, "SessionCreatedEvent");
    }

    public static SessionCreatedEvent of(UUID userId, UUID sessionId, String jti, String deviceName,
                                        String deviceType, String ipAddress, String userAgent,
                                        Instant expiresAt) {
        SessionCreatedEvent event = new SessionCreatedEvent();
        event.setUserId(userId);
        event.setSessionId(sessionId);
        event.setJti(jti);
        event.setDeviceName(deviceName);
        event.setDeviceType(deviceType);
        event.setIpAddress(ipAddress);
        event.setUserAgent(userAgent);
        event.setExpiresAt(expiresAt);
        event.setCreatedAt(Instant.now());
        event.setAggregateId(userId.toString());
        return event;
    }
}
