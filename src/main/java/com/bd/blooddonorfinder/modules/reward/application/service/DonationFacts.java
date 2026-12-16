package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationConfirmation;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;

import java.time.Duration;
import java.util.UUID;

/**
 * Everything the rules need to know about one donation.
 *
 * @param confirmation   null for donations from before points existed
 * @param timeToAccept   from the first alert or invitation; null when unknown
 * @param isTooSoon      the donor had not rested long enough, so it earns nothing
 * @param isRepeatedPair the same two people had a donation in the last year
 */
public record DonationFacts(UUID donationId, UUID donorId, UUID requesterId, BloodGroup neededGroup,
                            RequestUrgency urgency, DonationConfirmation confirmation, Duration timeToAccept,
                            boolean hasCheckedReport, boolean isFirst, boolean isTooSoon, boolean isRepeatedPair) {

    /** Bonuses need a donation that somebody checked, between people who do not just trade points. */
    public boolean earnsBonuses() {
        return !isTooSoon && !isRepeatedPair
                && (confirmation == DonationConfirmation.REQUESTER || confirmation == DonationConfirmation.ADMIN);
    }
}
