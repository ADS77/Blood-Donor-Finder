package com.bd.blooddonorfinder.persistence;

import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.bd.blooddonorfinder.modules.user.application.service.UserService;
import com.bd.blooddonorfinder.modules.admin.application.dto.RepeatedPairDto;
import com.bd.blooddonorfinder.modules.admin.application.service.RepeatedPairService;
import com.bd.blooddonorfinder.modules.admin.application.service.RewardCorrectionService;
import com.bd.blooddonorfinder.modules.admin.application.dto.RewardLedgerEntryDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.RewardCorrection;
import java.util.EnumSet;
import java.util.Map;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationConfirmation;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.domain.model.notification.Notification;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.reward.application.service.AccountRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.reward.application.dto.BadgeDto;
import com.bd.blooddonorfinder.modules.reward.application.service.DonationFactsReader;
import com.bd.blooddonorfinder.modules.reward.application.service.DonationRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.RatingRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.RequestRewards;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEngine;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardQueryService;
import com.bd.blooddonorfinder.modules.admin.application.service.RewardRuleService;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardEntryDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.RewardRuleUpdate;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.user.application.service.UserDataEraser;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** From a confirmed donation to points, against the real schema and the seeded rules. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
@DataJpaTest
@Import({RewardEngine.class, RewardEvents.class, RewardQueryService.class, RewardRuleService.class,
        DonationFactsReader.class, DonationRewards.class, RatingRewards.class, RequestRewards.class,
        AccountRewards.class, DonationGap.class, UserDataEraser.class, RewardCorrectionService.class,
        RepeatedPairService.class, BadgeService.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USER}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class RewardPersistenceTest {

    @Autowired
    private RewardEngine engine;
    @Autowired
    private RewardEvents events;
    @Autowired
    private RewardQueryService rewards;
    @Autowired
    private RewardRuleService rules;
    @Autowired
    private RewardCorrectionService corrections;
    @Autowired
    private RepeatedPairService repeatedPairs;
    @Autowired
    private BadgeService badges;
    @MockitoBean
    private UserService userService;
    @Autowired
    private UserDataEraser eraser;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    private User donor;
    private User requester;

    @BeforeEach
    void savePeople() {
        donor = persistedUser();
        donor.setDocumentVerified(true);
        requester = persistedUser();
        when(userService.findById(donor.getId())).thenReturn(donor);
    }

    @Test
    void everyCode_hasARule() {
        assertEquals(EnumSet.complementOf(EnumSet.of(RewardCode.ADMIN_CORRECTION, RewardCode.REVERSED)).stream().map(Enum::name).collect(Collectors.toSet()),
                rules.list().stream().map(rule -> rule.code()).collect(Collectors.toSet()));
    }

    @Test
    void donation_isRewardedOnceEvenWhenItIsProcessedAgain() {
        // Two days after the request, but ten minutes after the donor heard about it
        DonationRecord donation = donation(requester, Instant.now(), DonationConfirmation.REQUESTER,
                Duration.ofDays(2), Duration.ofMinutes(10));

        events.record(RewardEventType.DONATION_CONFIRMED, donation.getId());
        events.record(RewardEventType.DONATION_CONFIRMED, donation.getId());
        entityManager.flush();
        List<UUID> due = engine.findDue(100);
        assertEquals(Map.of(donor.getId(), 215), engine.process(due.get(0)));
        assertEquals(Map.of(), engine.process(due.get(1)), "nothing new to tell");
        entityManager.flush();
        entityManager.clear();

        assertEquals(Set.of("DONATION_CONFIRMED", "ACCEPTED_VERY_FAST", "URGENT_REQUEST", "CHECKED_BLOOD_REPORT",
                "FIRST_DONATION"), codes());
        assertEquals(215, rewards.summary(donor.getId()).points());
        assertEquals(5, rewards.history(donor.getId(), 0, 2).totalElements());
        assertTrue(engine.findDue(100).isEmpty());
    }

    @Test
    void secondDonation_countsTheRestAndThePair() {
        Instant lastSpring = Instant.now().minus(Duration.ofDays(200));
        donation(requester, lastSpring, DonationConfirmation.REQUESTER, Duration.ofDays(2), null);

        reward(donation(requester, Instant.now(), DonationConfirmation.REQUESTER, Duration.ofDays(2), null));
        assertEquals(100, rewards.summary(donor.getId()).points(), "same pair within a year");

        reward(donation(persistedUser(), Instant.now(), DonationConfirmation.REQUESTER, Duration.ofDays(2), null));
        assertEquals(100, rewards.summary(donor.getId()).points(), "not rested");
    }

    @Test
    void changedRule_countsForLaterDonationsOnly() {
        reward(donation(requester, Instant.now(), DonationConfirmation.AUTOMATIC, Duration.ofDays(2), null));
        rules.update(requester.getId(), RewardCode.DONATION_CONFIRMED, new RewardRuleUpdate(70, null, true, 1));
        entityManager.flush();
        User other = donor = persistedUser();

        reward(donation(requester, Instant.now(), DonationConfirmation.AUTOMATIC, Duration.ofDays(2), null));

        assertEquals(70, rewards.summary(other.getId()).points());
    }

    @Test
    void failure_waitsBeforeTheNextTry() {
        events.record(RewardEventType.BLOOD_REPORT_APPROVED, donor.getId());
        entityManager.flush();
        UUID eventId = engine.findDue(100).get(0);

        engine.recordFailure(eventId, new IllegalStateException("x".repeat(900)));
        entityManager.flush();

        assertTrue(engine.findDue(100).isEmpty());
    }

    @Test
    void erasedAccount_losesItsPoints() {
        events.record(RewardEventType.BLOOD_REPORT_APPROVED, donor.getId());
        processAll();
        assertEquals(150, rewards.summary(donor.getId()).points());

        eraser.erase(donor.getId());

        assertEquals(0, rewards.summary(donor.getId()).points());
        assertTrue(rewards.completeHistory(donor.getId()).isEmpty());
    }

    @Test
    void corrections_areAddedOnceAndCanBeReversedOnce() {
        events.record(RewardEventType.BLOOD_REPORT_APPROVED, donor.getId());
        processAll();
        UUID adminId = UUID.randomUUID();
        RewardCorrection correction = new RewardCorrection(UUID.randomUUID(), -50, "Entered twice");

        corrections.correct(adminId, donor.getId(), correction);
        assertEquals(100, corrections.correct(adminId, donor.getId(), correction).points());
        assertEquals("Entered twice", rewards.completeHistory(donor.getId()).get(0).note());

        UUID correctionEntry = rewards.completeHistory(donor.getId()).get(0).id();
        corrections.reverse(adminId, correctionEntry, "It was right after all");
        assertEquals(150, corrections.reverse(adminId, correctionEntry, "Again").points());

        List<RewardLedgerEntryDto> ledger = corrections.history(donor.getId(), 0, 10).data();
        assertEquals(List.of("REVERSED", "ADMIN_CORRECTION", "BLOOD_REPORT_APPROVED"),
                ledger.stream().map(RewardLedgerEntryDto::code).toList());
        assertEquals(List.of(false, true, false), ledger.stream().map(RewardLedgerEntryDto::reversed).toList());
        assertEquals(List.of(false, false, true), ledger.stream().map(RewardLedgerEntryDto::reversible).toList());
    }

    @Test
    void badge_followsThePointsIncludingAReversal() {
        reward(donation(requester, Instant.now(), DonationConfirmation.REQUESTER, Duration.ofDays(2), null));
        assertTrue(badges.findDue(1000).contains(donor.getId()));

        assertEquals(List.of("First Donation"), badges.update(donor.getId()));
        entityManager.flush();
        assertEquals(List.of(), badges.update(donor.getId()), "nothing changed since");
        assertEquals(List.of("First Donation"), badges.titles(donor.getId()));

        UUID entryId = rewards.completeHistory(donor.getId()).stream()
                .filter(entry -> "DONATION_CONFIRMED".equals(entry.code())).findFirst().orElseThrow().id();
        corrections.reverse(UUID.randomUUID(), entryId, "It did not take place");
        assertEquals(List.of(), badges.update(donor.getId()));
        entityManager.flush();
        entityManager.clear();

        assertEquals(List.of(), badges.titles(donor.getId()));
        assertEquals(List.of("FIRST_DONATION", "FREQUENT_DONOR", "LIFE_SAVER", "HERO_DONOR", "QUICK_RESPONDER",
                "RELIABLE", "TRUSTED_REQUESTER"), badges.overview(donor.getId()).stream().map(BadgeDto::code).toList());
    }

    @Test
    void erasedAccount_losesItsBadges() {
        reward(donation(requester, Instant.now(), DonationConfirmation.REQUESTER, Duration.ofDays(2), null));
        badges.update(donor.getId());
        entityManager.flush();

        eraser.erase(donor.getId());
        entityManager.clear();

        assertEquals(List.of(), badges.titles(donor.getId()));
    }

    @Test
    void repeatedPairs_listsTheSameTwoPeopleWithinAYear() {
        donation(requester, Instant.now().minus(Duration.ofDays(200)), DonationConfirmation.REQUESTER,
                Duration.ofDays(2), null);
        donation(requester, Instant.now(), DonationConfirmation.REQUESTER, Duration.ofDays(2), null);
        User other = persistedUser();
        donation(other, Instant.now(), DonationConfirmation.REQUESTER, Duration.ofDays(2), null);
        donation(other, Instant.now().minus(Duration.ofDays(400)), DonationConfirmation.REQUESTER,
                Duration.ofDays(2), null);

        List<RepeatedPairDto> found = repeatedPairs.list().stream()
                .filter(pair -> pair.donorId().equals(donor.getId())).toList();

        assertEquals(1, found.size());
        assertEquals(requester.getId(), found.get(0).requesterId());
        assertEquals("Test User", found.get(0).requesterName());
        assertEquals(2, found.get(0).donations());
    }

    private void reward(DonationRecord donation) {
        events.record(RewardEventType.DONATION_CONFIRMED, donation.getId());
        processAll();
    }

    private void processAll() {
        entityManager.flush();
        entityManager.clear();
        List<UUID> due = engine.findDue(100);
        due.forEach(engine::process);
        entityManager.flush();
        entityManager.clear();
    }

    private Set<String> codes() {
        return rewards.completeHistory(donor.getId()).stream().map(RewardEntryDto::code).collect(Collectors.toSet());
    }

    private DonationRecord donation(User from, Instant donatedAt, DonationConfirmation confirmation,
                                    Duration requestAge, Duration alertAge) {
        BloodRequest request = new BloodRequest();
        request.setRequester(from);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(1);
        request.setStatus(RequestStatus.FULFILLED);
        request.setUrgency(RequestUrgency.URGENT);
        request.setGeoLocation(dhaka());
        request.setRequestTime(LocalDateTime.now().minus(requestAge));
        request.setExpiresAt(LocalDateTime.now().plusDays(1));
        entityManager.persist(request);
        entityManager.persist(DonorAcceptance.create(request, donor));
        if (alertAge != null) {
            Notification alert = new Notification();
            alert.setRecipient(donor);
            alert.setType(NotificationType.URGENT_REQUEST_ALERT);
            alert.setReferenceId(request.getId());
            entityManager.persist(alert);
            entityManager.flush();
            jdbcTemplate.update("UPDATE notification SET created_at = ? WHERE id = ?",
                    LocalDateTime.now().minus(alertAge), alert.getId());
        }
        DonationRecord donation = new DonationRecord();
        donation.setRequest(request);
        donation.setDonor(donor);
        donation.setRequester(from);
        donation.setBloodGroup(BloodGroup.A_POSITIVE);
        donation.setDonatedAt(donatedAt);
        donation.setConfirmation(confirmation);
        entityManager.persist(donation);
        entityManager.flush();
        return donation;
    }

    private User persistedUser() {
        User person = new User("Test", "User", BloodGroup.A_POSITIVE);
        person.setPassword("not-a-password");
        person.setGeoLocation(dhaka());
        entityManager.persist(person);
        return person;
    }

    private static GeoLocation dhaka() {
        GeoLocation location = new GeoLocation();
        location.setCity("Dhaka");
        location.setDistrict("Dhaka");
        location.setCountry("Bangladesh");
        return location;
    }
}
