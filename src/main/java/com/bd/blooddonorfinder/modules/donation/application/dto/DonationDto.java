package com.bd.blooddonorfinder.modules.donation.application.dto;

import java.util.UUID;

/**
 * One completed donation (requester's perspective: request id; donor's: history).
 *
 * @param canRate only set in the history: the donor can still rate the requester
 */
public record DonationDto(
        UUID id,
        UUID requestId,
        UUID donorId,
        UUID requesterId,
        String bloodGroup,
        long donatedAtEpochMs,
        Integer rating,
        String review,
        boolean canRate) {
}
