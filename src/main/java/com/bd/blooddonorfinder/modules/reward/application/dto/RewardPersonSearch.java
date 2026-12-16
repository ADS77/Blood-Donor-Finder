package com.bd.blooddonorfinder.modules.reward.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param identifier the complete email address or phone number (+880…) of the account */
public record RewardPersonSearch(
        @NotBlank(message = "identifier is required")
        @Size(max = 254, message = "identifier can't exceed 254 characters") String identifier) {
}
