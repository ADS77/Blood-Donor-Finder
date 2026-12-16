package com.bd.blooddonorfinder.modules.reward.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * @param limitMinutes only for rules about speed
 * @param version      the version the admin edited, so nobody overwrites a newer one
 */
public record RewardRuleUpdate(
        @NotNull(message = "points is required")
        @Min(value = 0, message = "points can't be negative")
        @Max(value = 1000, message = "points can't exceed 1000") Integer points,
        @Min(value = 1, message = "limitMinutes must be at least 1")
        @Max(value = 43200, message = "limitMinutes can't exceed 30 days") Integer limitMinutes,
        @NotNull(message = "enabled is required") Boolean enabled,
        @NotNull(message = "version is required") Integer version) {
}
