package com.bd.blooddonorfinder.modules.reward.domain.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Optional;

/** What someone's points add up to. Recognition only: a level gives no advantage. */
@Getter
@RequiredArgsConstructor
public enum RewardLevel {

    NEWCOMER("Newcomer", 0),
    HELPER("Helper", 100),
    SUPPORTER("Supporter", 400),
    CHAMPION("Champion", 1000),
    GUARDIAN("Guardian", 2000),
    LEGEND("Legend", 4000);

    private final String title;
    private final long minPoints;

    public static RewardLevel of(long points) {
        RewardLevel reached = NEWCOMER;
        for (RewardLevel level : values()) {
            if (points >= level.minPoints) {
                reached = level;
            }
        }
        return reached;
    }

    public int number() {
        return ordinal() + 1;
    }

    public Optional<RewardLevel> next() {
        return this == LEGEND ? Optional.empty() : Optional.of(values()[ordinal() + 1]);
    }
}
