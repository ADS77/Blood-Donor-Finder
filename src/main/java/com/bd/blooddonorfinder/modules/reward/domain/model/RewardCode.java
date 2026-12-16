package com.bd.blooddonorfinder.modules.reward.domain.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What points are given for. The number of points is in {@link RewardRule}. */
@Getter
@RequiredArgsConstructor
public enum RewardCode {
    // Donor, per donation
    DONATION_CONFIRMED(false),
    ACCEPTED_VERY_FAST(true),
    ACCEPTED_FAST(true),
    ACCEPTED_SOON(true),
    URGENT_REQUEST(false),
    CRITICAL_REQUEST(false),
    RARE_BLOOD_GROUP(false),
    CHECKED_BLOOD_REPORT(false),
    FIVE_STARS(false),
    FOUR_STARS(false),
    // Requester, per request or donation
    REQUEST_COMPLETED(false),
    CLAIM_ANSWERED(true),
    DONOR_RATED(false),
    GOOD_REQUESTER(false),
    // Once per person
    FIRST_DONATION(false),
    BLOOD_REPORT_APPROVED(false),
    PROFILE_COMPLETED(false),
    // By an admin; these have no rule
    ADMIN_CORRECTION(false),
    /** Takes back another entry, which is the source. */
    REVERSED(false);

    /** Whether the rule only counts within a number of minutes. */
    private final boolean timed;
}
