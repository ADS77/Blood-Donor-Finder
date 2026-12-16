package com.bd.blooddonorfinder.modules.reward.application.dto;

import com.bd.blooddonorfinder.modules.user.domain.model.User;

import java.util.UUID;

/** Someone whose points an admin is looking at. */
public record RewardPersonDto(UUID userId, String name, String bloodGroup, boolean documentVerified, long points) {

    public static RewardPersonDto of(User user, long points) {
        return new RewardPersonDto(user.getId(), user.fullName(),
                user.getBloodGroup() != null ? user.getBloodGroup().name() : null, user.isDocumentVerified(), points);
    }
}
