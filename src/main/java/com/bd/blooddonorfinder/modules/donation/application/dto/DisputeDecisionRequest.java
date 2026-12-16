package com.bd.blooddonorfinder.modules.donation.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param approved whether the donation counts
 * @param reason   shown to the donor and to the requester
 */
public record DisputeDecisionRequest(
        @NotNull(message = "approved is required") Boolean approved,
        @NotBlank(message = "reason is required")
        @Size(max = 500, message = "reason can't exceed 500 characters") String reason) {
}
