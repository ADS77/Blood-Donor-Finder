package com.bd.blooddonorfinder.modules.reward.application.dto;

import com.bd.blooddonorfinder.modules.reward.domain.model.BadgeCriteria;
import com.bd.blooddonorfinder.modules.reward.domain.model.UserBadge;

/**
 * @param earnedAtEpochMs null while the person does not have the badge
 * @param progress        how much of the target is reached
 */
public record BadgeDto(String code, String title, String description, Long earnedAtEpochMs, int progress, int target) {

    public static BadgeDto of(BadgeCriteria texts, UserBadge earned, int progress, int target) {
        return new BadgeDto(texts.getBadgeType().name(), texts.getDisplayName(), texts.getDescription(),
                earned != null ? earned.getAwardedAt().toEpochMilli() : null, progress, target);
    }
}
