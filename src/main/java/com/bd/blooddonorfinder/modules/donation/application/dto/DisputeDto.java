package com.bd.blooddonorfinder.modules.donation.application.dto;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;

import java.time.Instant;
import java.util.UUID;

/**
 * A donation the two people disagree about, as an admin sees it.
 *
 * @param donorNotes what the donor wrote when they reported the donation
 * @param reason     what the requester says is wrong
 * @param closesWhenRejected whether a rejection ends the request, instead of opening it for other donors
 */
public record DisputeDto(UUID requestId, UUID donorId, String donorName, UUID requesterId, String requesterName,
                         String bloodGroup, Long donatedAtEpochMs, String donorNotes, String reason,
                         Long disputedAtEpochMs, boolean closesWhenRejected) {

    public static DisputeDto of(BloodRequest request) {
        return new DisputeDto(request.getId(),
                request.getAcceptedDonor().getId(), request.getAcceptedDonor().fullName(),
                request.getRequester().getId(), request.getRequester().fullName(),
                request.getBloodGroup().name(), toEpochMs(request.getDonatedAt()), request.getCompletionNotes(),
                request.getDisputeReason(), toEpochMs(request.getDisputedAt()), !request.needsSeveralDonors());
    }

    private static Long toEpochMs(Instant moment) {
        return moment != null ? moment.toEpochMilli() : null;
    }
}
