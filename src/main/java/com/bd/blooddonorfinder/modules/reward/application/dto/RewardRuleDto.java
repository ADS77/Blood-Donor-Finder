package com.bd.blooddonorfinder.modules.reward.application.dto;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;

public record RewardRuleDto(String code, int points, Integer limitMinutes, boolean enabled, int version,
                            long updatedAtEpochMs) {

    public static RewardRuleDto of(RewardRule rule) {
        return new RewardRuleDto(rule.getCode().name(), rule.getPoints(), rule.getLimitMinutes(), rule.isEnabled(),
                rule.getVersion(), rule.getCreatedAt().toEpochMilli());
    }
}
