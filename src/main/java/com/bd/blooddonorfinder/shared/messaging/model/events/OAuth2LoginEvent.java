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
public class OAuth2LoginEvent extends BaseEvent {
    private UUID userId;
    private String provider; // GOOGLE, FACEBOOK, APPLE
    private String providerUserId;
    private String email;
    private String ipAddress;
    private String userAgent;
    private boolean isNewUser;
    private Instant loginAt;

    public OAuth2LoginEvent() {
        super(KafkaTopics.OAUTH2_LOGIN, "OAuth2LoginEvent");
    }

    public static OAuth2LoginEvent of(UUID userId, String provider, String providerUserId,
                                     String email, String ipAddress, String userAgent,
                                     boolean isNewUser) {
        OAuth2LoginEvent event = new OAuth2LoginEvent();
        event.setUserId(userId);
        event.setProvider(provider);
        event.setProviderUserId(providerUserId);
        event.setEmail(email);
        event.setIpAddress(ipAddress);
        event.setUserAgent(userAgent);
        event.setNewUser(isNewUser);
        event.setLoginAt(Instant.now());
        event.setAggregateId(userId.toString());
        return event;
    }
}
