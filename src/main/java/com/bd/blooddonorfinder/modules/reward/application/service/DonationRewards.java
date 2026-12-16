package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Stream;

/** What a donor earns for one confirmed donation. */
@Component
@RequiredArgsConstructor
public class DonationRewards implements RewardCalculator {

    private final DonationFactsReader factsReader;

    @Override
    public Set<RewardEventType> handles() {
        return Set.of(RewardEventType.DONATION_CONFIRMED);
    }

    @Override
    public Stream<Award> calculate(RewardEvent event, RewardRuleBook rules) {
        return factsReader.read(event.getSourceId()).stream()
                .filter(facts -> !facts.isTooSoon())
                .flatMap(facts -> Stream.concat(
                        rules.award(RewardCode.DONATION_CONFIRMED, facts.donorId(), facts.donationId()),
                        facts.earnsBonuses() ? bonuses(facts, rules) : Stream.empty()));
    }

    private static Stream<Award> bonuses(DonationFacts facts, RewardRuleBook rules) {
        Stream<Award> forSpeed = facts.timeToAccept() == null ? Stream.empty()
                : rules.awardFastest(facts.timeToAccept(), facts.donorId(), facts.donationId(),
                        RewardCode.ACCEPTED_VERY_FAST, RewardCode.ACCEPTED_FAST, RewardCode.ACCEPTED_SOON);
        Stream<Award> forTheDonation = bonusCodes(facts)
                .flatMap(code -> rules.award(code, facts.donorId(), facts.donationId()));
        // Once per person, so the person is the source
        Stream<Award> forBeingNew = facts.isFirst()
                ? rules.award(RewardCode.FIRST_DONATION, facts.donorId(), facts.donorId()) : Stream.empty();
        return Stream.of(forSpeed, forTheDonation, forBeingNew).flatMap(awards -> awards);
    }

    private static Stream<RewardCode> bonusCodes(DonationFacts facts) {
        Stream.Builder<RewardCode> codes = Stream.builder();
        switch (facts.urgency()) {
            case CRITICAL -> codes.add(RewardCode.CRITICAL_REQUEST);
            case URGENT -> codes.add(RewardCode.URGENT_REQUEST);
            case ROUTINE -> { }
        }
        if (facts.neededGroup().isNegative()) {
            codes.add(RewardCode.RARE_BLOOD_GROUP);
        }
        if (facts.hasCheckedReport()) {
            codes.add(RewardCode.CHECKED_BLOOD_REPORT);
        }
        return codes.build();
    }
}
