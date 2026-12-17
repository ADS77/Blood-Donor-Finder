package com.bd.blooddonorfinder.modules.reward.domain.model;

import lombok.Getter;

import java.util.Map;
import java.util.Set;

/** How often something must have earned points for a badge. The texts are in {@link BadgeCriteria}. */
@Getter
public enum BadgeRule {

    FIRST_DONATION(BadgeType.FIRST_DONATION, 1, RewardCode.DONATION_CONFIRMED),
    FREQUENT_DONOR(BadgeType.FREQUENT_DONOR, 5, RewardCode.DONATION_CONFIRMED),
    LIFE_SAVER(BadgeType.LIFE_SAVER, 10, RewardCode.DONATION_CONFIRMED),
    HERO_DONOR(BadgeType.HERO_DONOR, 20, RewardCode.DONATION_CONFIRMED),
    QUICK_RESPONDER(BadgeType.QUICK_RESPONDER, 3, RewardCode.ACCEPTED_VERY_FAST, RewardCode.ACCEPTED_FAST),
    /** Also depends on how often the donor withdrew. */
    RELIABLE(BadgeType.RELIABLE, 3, RewardCode.DONATION_CONFIRMED),
    TRUSTED_REQUESTER(BadgeType.TRUSTED_REQUESTER, 3, RewardCode.REQUEST_COMPLETED);

    private final BadgeType type;
    private final int target;
    private final Set<RewardCode> codes;

    BadgeRule(BadgeType type, int target, RewardCode... codes) {
        this.type = type;
        this.target = target;
        this.codes = Set.of(codes);
    }

    /** @param counts how often the person earned points for each code */
    public int progress(Map<RewardCode, Integer> counts) {
        return Math.min(target, codes.stream().mapToInt(code -> counts.getOrDefault(code, 0)).sum());
    }

    /** Each of these replaces the one before it where only the best is shown. */
    public boolean isDonationMilestone() {
        return this == FIRST_DONATION || this == FREQUENT_DONOR || this == LIFE_SAVER || this == HERO_DONOR;
    }
}
