package com.bd.blooddonorfinder.modules.reward.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * @param correctionId made by the app, so that sending the same correction again changes nothing
 * @param points       how many to add, or below 0 how many to take away
 * @param reason       shown to the person
 */
public record RewardCorrection(
        @NotNull(message = "correctionId is required") UUID correctionId,
        @NotNull(message = "points is required")
        @Min(value = -10000, message = "points can't be below -10000")
        @Max(value = 10000, message = "points can't exceed 10000") Integer points,
        @NotBlank(message = "reason is required")
        @Size(max = 300, message = "reason can't exceed 300 characters") String reason) {
}
