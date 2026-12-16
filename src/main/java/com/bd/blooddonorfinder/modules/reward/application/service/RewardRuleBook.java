package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;

import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The rules that count now. Rules that are switched off simply give no award. */
public class RewardRuleBook {

    private final Map<RewardCode, RewardRule> rules;

    public RewardRuleBook(Collection<RewardRule> current) {
        this.rules = current.stream()
                .filter(RewardRule::givesPoints)
                .collect(Collectors.toMap(RewardRule::getCode, Function.identity()));
    }

    public Stream<Award> award(RewardCode code, UUID userId, UUID sourceId) {
        return find(code).map(rule -> new Award(userId, rule, sourceId)).stream();
    }

    /** The first of these rules whose time limit was met, and no other. */
    public Stream<Award> awardFastest(Duration taken, UUID userId, UUID sourceId, RewardCode... fastestFirst) {
        return Stream.of(fastestFirst)
                .flatMap(code -> find(code).stream())
                .filter(rule -> rule.allows(taken))
                .limit(1)
                .map(rule -> new Award(userId, rule, sourceId));
    }

    private Optional<RewardRule> find(RewardCode code) {
        return Optional.ofNullable(rules.get(code));
    }
}
