package com.bd.blooddonorfinder.persistence;

import com.bd.blooddonorfinder.modules.user.domain.repository.AccountSuspensionRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRating;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRatingRepository;
import org.springframework.data.domain.PageRequest;
import java.time.Instant;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import java.util.Set;
import com.bd.blooddonorfinder.modules.auth.domain.model.PasswordResetToken;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiType;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.PasswordResetTokenRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.application.service.UserAnonymizer;
import com.bd.blooddonorfinder.modules.user.application.service.UserDataEraser;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.PiiTokenRepository;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.model.UserBlock;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserBlockRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Password resets and account deletion against the real schema; its column
 * rules made both fail while every mocked test passed. Runs like
 * {@link InvitationPersistenceTest}, with foreign keys left on.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
@DataJpaTest
@Import({UserDataEraser.class, UserAnonymizer.class, DonorCommitments.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USER}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class AccountPersistenceTest {

    @Autowired
    private PasswordResetTokenRepository resetTokens;
    @Autowired
    private BloodRequestRepository requests;
    @Autowired
    private UserBlockRepository blocks;
    @Autowired
    private AccountSuspensionRepository suspensions;
    @Autowired
    private UserDataEraser eraser;
    @Autowired
    private UserAnonymizer anonymizer;
    @Autowired
    private PiiTokenRepository piiTokens;
    @Autowired
    private UserRepository users;
    @Autowired
    private DonationRecordRepository donationRecords;
    @Autowired
    private DonorCommitments commitments;
    @Autowired
    private DonationRatingRepository ratings;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    private User user;
    private PiiToken email;

    @BeforeEach
    void saveUser() {
        email = new PiiToken(PiiType.EMAIL, UUID.randomUUID().toString(), new byte[]{1});
        entityManager.persist(email);
        user = persistedUser(email);
    }

    @Test
    void resetToken_isSavedAndFound() {
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(user);
        token.setTokenHash("hash");
        token.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        resetTokens.saveAndFlush(token);

        assertTrue(resetTokens.findByTokenHashAndUsedAtIsNull("hash").isPresent());
    }

    @Test
    void erase_removesPersonalRowsAndPatientDetails() {
        blocks.saveAndFlush(UserBlock.of(persistedUser(null), user, null));
        BloodRequest request = openRequest();
        entityManager.flush();

        assertTrue(eraser.erase(user.getId()).isEmpty());

        entityManager.clear();
        assertNull(requests.findById(request.getId()).orElseThrow().getPatientName());
        assertEquals(0, count("user_block WHERE blocked_user_id = ?", user.getId()));
    }

    @Test
    void suspension_isKeptAfterItIsLiftedAndErasedWithTheAccount() {
        User admin = persistedUser(null);
        AccountSuspension first = suspensions.saveAndFlush(AccountSuspension.start(user, admin, "Spam"));
        first.lift(admin, "Was a mistake");
        suspensions.saveAndFlush(first);
        AccountSuspension second = suspensions.saveAndFlush(AccountSuspension.start(user, admin, "Spam again"));
        entityManager.clear();

        assertEquals(second.getId(), suspensions.findByUserIdAndLiftedAtIsNull(user.getId()).orElseThrow().getId());
        assertEquals(List.of(second.getId(), first.getId()),
                suspensions.findByUserIdOrderBySuspendedAtDesc(user.getId()).stream()
                        .map(AccountSuspension::getId).toList());
        assertEquals(List.of(second.getId()),
                suspensions.findByLiftedAtIsNullOrderBySuspendedAtDesc(PageRequest.of(0, 5)).stream()
                        .map(AccountSuspension::getId).toList());

        eraser.erase(user.getId());
        assertEquals(0, count("account_suspension WHERE user_id = ?", user.getId()));
    }

    @Test
    void lastDonation_onlyMovesForward() {
        entityManager.flush();
        LocalDateTime recent = LocalDateTime.of(2026, 11, 1, 9, 0);
        LocalDateTime older = LocalDateTime.of(2026, 1, 1, 9, 0);

        users.recordDonation(user.getId(), recent);
        users.recordDonation(user.getId(), older);
        users.advanceLastDonation(user.getId(), older);

        assertEquals(recent, users.findLastDonationDate(user.getId()));
        assertEquals(Set.of(user.getId()), users.findIdsDonatedSince(List.of(user.getId()), recent));
        assertTrue(users.findIdsDonatedSince(List.of(user.getId()), recent.plusSeconds(1)).isEmpty());
        assertTrue(donationRecords.findLatestDonatedAt(user.getId()).isEmpty());
    }

    @Test
    void donor_isBusyOnlyWhileTheRequestIsOpenAndTheyHaveNotWithdrawn() {
        User donor = persistedUser(null);
        BloodRequest request = openRequest();
        DonorAcceptance acceptance = DonorAcceptance.create(request, donor);
        entityManager.persist(acceptance);
        assertBusy(donor, true);

        request.setStatus(RequestStatus.PENDING_APPROVAL);
        assertBusy(donor, true);
        request.setStatus(RequestStatus.CANCELLED);
        assertBusy(donor, false);
        request.setStatus(RequestStatus.ACCEPTED);
        acceptance.withdraw("busy");
        assertBusy(donor, false);
    }

    private void assertBusy(User donor, boolean expected) {
        entityManager.flush();
        assertEquals(expected, commitments.isBusy(donor.getId()));
        assertEquals(expected, commitments.findBusyDonorIds().contains(donor.getId()));
    }

    @Test
    void rating_staysHiddenUntilItIsDue() {
        User donor = persistedUser(null);
        DonationRecord donation = new DonationRecord();
        donation.setRequest(openRequest());
        donation.setDonor(donor);
        donation.setRequester(user);
        donation.setBloodGroup(BloodGroup.A_POSITIVE);
        donation.setDonatedAt(Instant.now());
        entityManager.persist(donation);
        ratings.saveAndFlush(DonationRating.byRequester(donation, 4, "Thank you"));

        assertEquals(Set.of(donation.getId()), ratings.findRatedDonationIds(user.getId(), List.of(donation.getId())));
        assertTrue(ratings.findRatedDonationIds(donor.getId(), List.of(donation.getId())).isEmpty());
        assertEquals(List.of(donation.getId()), dueBy(LocalDateTime.now().plusDays(1)));
        assertTrue(dueBy(LocalDateTime.now().minusDays(1)).isEmpty());

        users.addDonorRating(donor.getId(), 4);
        users.addDonorRating(donor.getId(), 5);
        entityManager.clear();
        User rated = users.findById(donor.getId()).orElseThrow();
        assertEquals(4.5, rated.getRating());
        assertEquals(2L, rated.getRatingCount());

        ratings.findByDonationId(donation.getId()).forEach(rating -> rating.reveal(Instant.now()));
        entityManager.flush();
        assertTrue(dueBy(LocalDateTime.now().plusDays(1)).isEmpty());
    }

    private List<UUID> dueBy(LocalDateTime moment) {
        return ratings.findDonationIdsDueForReveal(moment, PageRequest.of(0, 10));
    }

    @Test
    void openRequests_areFoundByStatus() {
        BloodRequest request = openRequest();

        assertEquals(List.of(request.getId()),
                requests.findIdsByRequesterAndStatusIn(user.getId(), List.of(RequestStatus.PENDING)));
        assertTrue(requests.findIdsByRequesterAndStatusIn(user.getId(), List.of(RequestStatus.CANCELLED)).isEmpty());
    }

    @Test
    void contact_isErasedOnlyWhenNobodyUsesIt() {
        entityManager.flush();
        eraser.eraseContact(email.getId());
        assertEquals(1, count("pii_tokens WHERE id = ?", email.getId()));

        user.setEmailToken(null);
        entityManager.flush();
        eraser.eraseContact(email.getId());
        assertEquals(0, count("pii_tokens WHERE id = ?", email.getId()));
    }

    @Test
    void anonymizedAccount_freesItsEmailForANewOne() {
        PiiTokenizer tokenizer = new PiiTokenizer(piiTokens, "encryption-key", "hash-key");
        String address = UUID.randomUUID() + "@example.com";
        User abandoned = persistedUser(tokenizer.findOrCreate(address, PiiType.EMAIL));
        entityManager.flush();

        anonymizer.anonymize(abandoned);
        User replacement = persistedUser(tokenizer.findOrCreate(address, PiiType.EMAIL));
        entityManager.flush();
        entityManager.clear();

        PiiToken token = tokenizer.findByPlaintext(address).orElseThrow();
        assertEquals(replacement.getId(), users.findByEmailToken(token).orElseThrow().getId());
        assertNull(users.findById(abandoned.getId()).orElseThrow().getEmailToken());
    }

    @Test
    void privacySettings_surviveSaving() {
        user.setPrivacySettings(new PrivacySettingsDto(false, true, false).toMap());
        entityManager.flush();
        entityManager.clear();

        assertEquals(new PrivacySettingsDto(false, true, false),
                PrivacySettingsDto.of(users.findById(user.getId()).orElseThrow()));
    }

    private Integer count(String tableAndCondition, UUID id) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + tableAndCondition, Integer.class, id);
    }

    private BloodRequest openRequest() {
        BloodRequest request = new BloodRequest();
        request.setRequester(user);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(1);
        request.setStatus(RequestStatus.PENDING);
        request.setUrgency(RequestUrgency.ROUTINE);
        request.setPatientName("Patient");
        request.setGeoLocation(dhaka());
        request.setRequestTime(LocalDateTime.now());
        request.setExpiresAt(LocalDateTime.now().plusDays(1));
        entityManager.persist(request);
        return request;
    }

    private User persistedUser(PiiToken emailToken) {
        User person = new User("Test", "User", BloodGroup.A_POSITIVE);
        person.setPassword("not-a-password");
        person.setGeoLocation(dhaka());
        person.setEmailToken(emailToken);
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
