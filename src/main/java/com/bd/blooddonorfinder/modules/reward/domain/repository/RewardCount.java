package com.bd.blooddonorfinder.modules.reward.domain.repository;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;

/** How often someone earned points for one code. */
public record RewardCount(RewardCode code, long count) {
}
