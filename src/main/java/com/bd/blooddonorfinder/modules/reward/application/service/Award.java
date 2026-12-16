package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;

import java.util.UUID;

/** Points to give: to whom, under which rule and for what. */
public record Award(UUID userId, RewardRule rule, UUID sourceId) {
}
