package com.bd.blooddonorfinder.modules.reward;

import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationConfirmation;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRating;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRatingRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.reward.application.service.Award;
import com.bd.blooddonorfinder.modules.reward.application.service.DonationFacts;
import com.bd.blooddonorfinder.modules.reward.application.service.DonationFactsReader;
import com.bd.blooddonorfinder.modules.reward.application.service.DonationRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.RatingRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.RequestRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardCalculator;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardRuleBook;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** Who earns how many points, with the points the server starts with. */
@ExtendWith(MockitoExtension.class)
class RewardCalculatorsTest {

    private static final RewardRuleBook RULES = new RewardRuleBook(List.of(
            RewardRule.first(RewardCode.DONATION_CONFIRMED, 100, null),
            RewardRule.first(RewardCode.ACCEPTED_VERY_FAST, 30, 15),
            RewardRule.first(RewardCode.ACCEPTED_FAST, 20, 60),
            RewardRule.first(RewardCode.ACCEPTED_SOON, 10, 360),
            RewardRule.first(RewardCode.URGENT_REQUEST, 20, null),
            RewardRule.first(RewardCode.CRITICAL_REQUEST, 40, null),
            RewardRule.first(RewardCode.RARE_BLOOD_GROUP, 20, null),
            RewardRule.first(RewardCode.CHECKED_BLOOD_REPORT, 15, null),
            RewardRule.first(RewardCode.FIRST_DONATION, 50, null),
            RewardRule.first(RewardCode.FIVE_STARS, 20, null),
            RewardRule.first(RewardCode.FOUR_STARS, 10, null),
            RewardRule.first(RewardCode.DONOR_RATED, 5, null),
            RewardRule.first(RewardCode.GOOD_REQUESTER, 5, null),
            RewardRule.first(RewardCode.CLAIM_ANSWERED, 10, 1440)));

    @Mock
    private DonationFactsReader factsReader;
    @Mock
    private DonationRatingRepository ratingRepository;
    @Mock
    private BloodRequestRepository requestRepository;

    private final UUID donationId = UUID.randomUUID();
    private final User donor = user();
    private final User requester = user();

    @Test
    void donation_addsUpEveryBonus() {
        given(facts(DonationConfirmation.REQUESTER, 40, false, false));

        assertEquals(Map.of(RewardCode.DONATION_CONFIRMED, 100, RewardCode.ACCEPTED_FAST, 20,
                RewardCode.URGENT_REQUEST, 20, RewardCode.CHECKED_BLOOD_REPORT, 15), donationPoints());
    }

    @ParameterizedTest
    @CsvSource({"0, 30", "15, 30", "16, 20", "60, 20", "61, 10", "360, 10", "361, 0"})
    void speed_earnsOnlyTheBestLevel(long minutes, int expected) {
        given(facts(DonationConfirmation.REQUESTER, minutes, false, false));

        int speedPoints = donationPoints().entrySet().stream()
                .filter(entry -> entry.getKey().isTimed())
                .mapToInt(Map.Entry::getValue).sum();

        assertEquals(expected, speedPoints);
    }

    @Test
    void uncheckedOrRepeatedDonations_earnOnlyTheBase() {
        Map<RewardCode, Integer> base = Map.of(RewardCode.DONATION_CONFIRMED, 100);

        given(facts(DonationConfirmation.AUTOMATIC, 5, false, false));
        assertEquals(base, donationPoints());
        given(facts(null, 5, false, false));
        assertEquals(base, donationPoints());
        given(facts(DonationConfirmation.REQUESTER, 5, false, true));
        assertEquals(base, donationPoints());
    }

    @Test
    void donationTooSoonAfterTheLastOne_earnsNothing() {
        given(facts(DonationConfirmation.REQUESTER, 5, true, false));

        assertTrue(donationPoints().isEmpty());
    }

    @Test
    void criticalRequestForARareGroup_andTheFirstDonation() {
        given(new DonationFacts(donationId, donor.getId(), requester.getId(), BloodGroup.O_NEGATIVE,
                RequestUrgency.CRITICAL, DonationConfirmation.ADMIN, null, false, true, false, false));

        List<Award> awards = new DonationRewards(factsReader)
                .calculate(event(RewardEventType.DONATION_CONFIRMED, donationId), RULES).toList();

        assertEquals(210, awards.stream().mapToInt(award -> award.rule().getPoints()).sum());
        Award first = awards.stream()
                .filter(award -> award.rule().getCode() == RewardCode.FIRST_DONATION).findFirst().orElseThrow();
        assertEquals(donor.getId(), first.sourceId(), "counts once per person, not per donation");
    }

    @ParameterizedTest
    @CsvSource({"5, 20", "4, 10", "3, 0", "1, 0"})
    void donorStars_earnPoints(int stars, int expected) {
        given(facts(DonationConfirmation.REQUESTER, 5, false, false));

        assertEquals(expected, ratingPoints(RewardEventType.RATING_REVEALED,
                DonationRating.byRequester(donation(), stars, null), donor));
    }

    @ParameterizedTest
    @CsvSource({"5, 5", "4, 5", "3, 0"})
    void requesterStars_earnPoints(int stars, int expected) {
        given(facts(DonationConfirmation.REQUESTER, 5, false, false));

        assertEquals(expected, ratingPoints(RewardEventType.RATING_REVEALED,
                DonationRating.byDonor(donation(), stars, null), requester));
    }

    @Test
    void ratingTheDonor_earnsTheSameForAnyNumberOfStars() {
        given(facts(DonationConfirmation.REQUESTER, 5, false, false));

        assertEquals(5, ratingPoints(RewardEventType.RATING_GIVEN,
                DonationRating.byRequester(donation(), 1, null), requester));
    }

    @Test
    void ratingsOfARepeatedPair_earnNothing() {
        given(facts(DonationConfirmation.REQUESTER, 5, false, true));

        assertEquals(0, ratingPoints(RewardEventType.RATING_REVEALED,
                DonationRating.byRequester(donation(), 5, null), donor));
    }

    @Test
    void answeringAClaim_earnsPointsOnlyWithinADay() {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        when(requestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        RewardCalculator calculator = new RequestRewards(requestRepository);

        assertEquals(10, points(calculator, RewardEvent.of(RewardEventType.CLAIM_ANSWERED, request.getId(),
                Instant.now().minus(Duration.ofHours(23))), requester));
        assertEquals(0, points(calculator, RewardEvent.of(RewardEventType.CLAIM_ANSWERED, request.getId(),
                Instant.now().minus(Duration.ofHours(25))), requester));
    }

    @Test
    void disabledRule_givesNoPoints() {
        RewardRule off = RewardRule.first(RewardCode.DONATION_CONFIRMED, 100, null).next(100, null, false, null);

        assertEquals(0, new RewardRuleBook(List.of(off))
                .award(RewardCode.DONATION_CONFIRMED, donor.getId(), donationId).count());
    }

    private void given(DonationFacts facts) {
        when(factsReader.read(donationId)).thenReturn(Optional.of(facts));
    }

    private Map<RewardCode, Integer> donationPoints() {
        return new DonationRewards(factsReader)
                .calculate(event(RewardEventType.DONATION_CONFIRMED, donationId), RULES)
                .collect(Collectors.toMap(award -> award.rule().getCode(), award -> award.rule().getPoints()));
    }

    private int ratingPoints(RewardEventType type, DonationRating rating, User expectedPerson) {
        UUID ratingId = UUID.randomUUID();
        when(ratingRepository.findById(ratingId)).thenReturn(Optional.of(rating));
        return points(new RatingRewards(ratingRepository, factsReader), event(type, ratingId), expectedPerson);
    }

    private static int points(RewardCalculator calculator, RewardEvent event, User expectedPerson) {
        return calculator.calculate(event, RULES)
                .peek(award -> assertEquals(expectedPerson.getId(), award.userId()))
                .mapToInt(award -> award.rule().getPoints()).sum();
    }

    private DonationFacts facts(DonationConfirmation confirmation, long minutes, boolean isTooSoon, boolean isRepeated) {
        return new DonationFacts(donationId, donor.getId(), requester.getId(), BloodGroup.A_POSITIVE,
                RequestUrgency.URGENT, confirmation, Duration.ofMinutes(minutes), true, false, isTooSoon, isRepeated);
    }

    private DonationRecord donation() {
        DonationRecord donation = new DonationRecord();
        donation.setId(donationId);
        donation.setDonor(donor);
        donation.setRequester(requester);
        return donation;
    }

    private static RewardEvent event(RewardEventType type, UUID sourceId) {
        return RewardEvent.of(type, sourceId, null);
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }
}
