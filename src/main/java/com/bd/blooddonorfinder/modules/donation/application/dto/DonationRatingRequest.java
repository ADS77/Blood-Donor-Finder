package com.bd.blooddonorfinder.modules.donation.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A donor's or requester's rating of the other one. */
public record DonationRatingRequest(
        @NotNull(message = "rating is required")
        @Min(value = 1, message = "rating must be between 1 and 5")
        @Max(value = 5, message = "rating must be between 1 and 5") Integer rating,
        @Size(max = 500, message = "review can't exceed 500 characters") String review) {
}
