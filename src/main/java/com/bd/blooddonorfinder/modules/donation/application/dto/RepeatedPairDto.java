package com.bd.blooddonorfinder.modules.donation.application.dto;

import com.bd.blooddonorfinder.modules.donation.domain.repository.RepeatedPair;

import java.util.UUID;

public record RepeatedPairDto(UUID donorId, String donorName, UUID requesterId, String requesterName,
                              long donations, long lastDonatedAtEpochMs) {

    public static RepeatedPairDto of(RepeatedPair pair) {
        return new RepeatedPairDto(pair.donorId(), pair.donorName().trim(), pair.requesterId(),
                pair.requesterName().trim(), pair.donations(), pair.lastDonatedAt().toEpochMilli());
    }
}
