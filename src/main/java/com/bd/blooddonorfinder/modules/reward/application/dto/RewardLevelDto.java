package com.bd.blooddonorfinder.modules.reward.application.dto;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardLevel;

/** @param nextTitle null, like {@code nextPoints}, at the highest level */
public record RewardLevelDto(int number, String title, long fromPoints, String nextTitle, Long nextPoints) {

    public static RewardLevelDto of(RewardLevel level) {
        return new RewardLevelDto(level.number(), level.getTitle(), level.getMinPoints(),
                level.next().map(RewardLevel::getTitle).orElse(null),
                level.next().map(RewardLevel::getMinPoints).orElse(null));
    }
}
