package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRating;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRatingRepository;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Points for rating the donor, and for a good rating once the rated person may see it. */
@Component
@RequiredArgsConstructor
public class RatingRewards implements RewardCalculator {

    private static final int FIVE_STARS = 5;
    private static final int FOUR_STARS = 4;

    private final DonationRatingRepository ratingRepository;
    private final DonationFactsReader factsReader;

    @Override
    public Set<RewardEventType> handles() {
        return Set.of(RewardEventType.RATING_GIVEN, RewardEventType.RATING_REVEALED);
    }

    @Override
    public Stream<Award> calculate(RewardEvent event, RewardRuleBook rules) {
        return ratingRepository.findById(event.getSourceId())
                .filter(this::countsForBonuses)
                .stream()
                .flatMap(rating -> event.getType() == RewardEventType.RATING_GIVEN
                        ? forTheRater(rating, rules) : forTheRated(rating, rules));
    }

    private boolean countsForBonuses(DonationRating rating) {
        return factsReader.read(rating.getDonation().getId()).filter(DonationFacts::earnsBonuses).isPresent();
    }

    private static Stream<Award> forTheRater(DonationRating rating, RewardRuleBook rules) {
        return rating.isAboutTheDonor()
                ? rules.award(RewardCode.DONOR_RATED, rating.getRater().getId(), rating.getDonation().getId())
                : Stream.empty();
    }

    private static Stream<Award> forTheRated(DonationRating rating, RewardRuleBook rules) {
        return earnedCode(rating).stream()
                .flatMap(code -> rules.award(code, rating.getRatee().getId(), rating.getDonation().getId()));
    }

    private static Optional<RewardCode> earnedCode(DonationRating rating) {
        if (rating.getStars() < FOUR_STARS) {
            return Optional.empty();
        }
        if (!rating.isAboutTheDonor()) {
            return Optional.of(RewardCode.GOOD_REQUESTER);
        }
        return Optional.of(rating.getStars() == FIVE_STARS ? RewardCode.FIVE_STARS : RewardCode.FOUR_STARS);
    }
}
