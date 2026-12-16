package com.bd.blooddonorfinder.modules.reward.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param reason shown to the person */
public record RewardReversal(
        @NotBlank(message = "reason is required")
        @Size(max = 300, message = "reason can't exceed 300 characters") String reason) {
}
