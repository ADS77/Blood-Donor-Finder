package com.bd.blooddonorfinder.modules.reward.domain.model;


/** Actions that can earn points. Each says what {@link RewardEvent#getSourceId()} refers to. */
public enum RewardEventType {
    /** Source: donation. */
    DONATION_CONFIRMED,
    /** Source: rating. Given, but not visible to the other person yet. */
    RATING_GIVEN,
    /** Source: rating. Points before this would give the rating away. */
    RATING_REVEALED,
    /** Source: blood request. The requester confirmed or disputed a donor's claim. */
    CLAIM_ANSWERED,
    /** Source: blood request. The requester confirmed the last donation. */
    REQUEST_COMPLETED,
    /** Source: user. */
    BLOOD_REPORT_APPROVED,
    /** Source: user. */
    PROFILE_PHOTO_ADDED
}
