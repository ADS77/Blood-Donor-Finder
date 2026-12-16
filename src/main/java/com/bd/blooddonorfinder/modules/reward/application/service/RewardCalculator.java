package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;

import java.util.Set;
import java.util.stream.Stream;

/** Decides who earns what for some types of events. */
public interface RewardCalculator {

    Set<RewardEventType> handles();

    Stream<Award> calculate(RewardEvent event, RewardRuleBook rules);
}
