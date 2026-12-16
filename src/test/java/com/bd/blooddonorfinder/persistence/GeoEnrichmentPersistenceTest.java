package com.bd.blooddonorfinder.persistence;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Who is looked up when, and which position wins. Runs like {@link InvitationPersistenceTest}. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USER}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class GeoEnrichmentPersistenceTest {

    private static final int QUICK_ATTEMPTS = 3;
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final Instant SLOW_RETRY_BEFORE = NOW.minus(Duration.ofHours(6));
    private static final Instant ABANDONED_BEFORE = NOW.minus(Duration.ofMinutes(30));

    @Autowired
    private UserRepository users;
    @Autowired
    private EntityManager entityManager;

    @Test
    void due_areNewOnesRestedOnesAndAbandonedOnes() {
        UUID fresh = account(GeoStatus.PENDING, 0, null);
        UUID failedOnce = account(GeoStatus.PENDING, 1, NOW.minusSeconds(60));
        UUID rested = account(GeoStatus.PENDING, 4, NOW.minus(Duration.ofHours(7)));
        UUID abandoned = account(GeoStatus.PROCESSING, 0, NOW.minus(Duration.ofHours(1)));
        UUID resting = account(GeoStatus.PENDING, 4, NOW.minus(Duration.ofHours(5)));
        UUID running = account(GeoStatus.PROCESSING, 0, NOW.minusSeconds(60));
        UUID done = account(GeoStatus.COMPLETED, 0, null);
        UUID givenUp = account(GeoStatus.FAILED, 10, null);
        entityManager.flush();

        List<UUID> due = users.findDueForGeoEnrichment(QUICK_ATTEMPTS, SLOW_RETRY_BEFORE, ABANDONED_BEFORE,
                PageRequest.of(0, 1000));

        assertTrue(due.containsAll(List.of(fresh, failedOnce, rested, abandoned)));
        assertTrue(due.indexOf(fresh) < due.indexOf(failedOnce) && due.indexOf(failedOnce) < due.indexOf(rested));
        List.of(resting, running, done, givenUp).forEach(other -> assertFalse(due.contains(other)));
    }

    @Test
    void claim_isGivenOnceUntilItIsAbandoned() {
        UUID id = account(GeoStatus.PENDING, 0, null);
        entityManager.flush();

        assertEquals(1, users.claimForGeoEnrichment(id, NOW, ABANDONED_BEFORE));
        assertEquals(0, users.claimForGeoEnrichment(id, NOW, ABANDONED_BEFORE));
        assertEquals(1, users.claimForGeoEnrichment(id, NOW.plus(Duration.ofHours(1)), NOW.plusSeconds(1)));
    }

    @Test
    void foundPosition_isSavedWithAFreshnessStamp() {
        UUID id = account(GeoStatus.PROCESSING, 1, NOW);
        entityManager.flush();

        assertEquals(1, users.applyGeoEnrichment(id, 23.85, 90.26, GeoStatus.COMPLETED, NOW));

        GeoLocation saved = reload(id);
        assertEquals(GeoStatus.COMPLETED, saved.getGeoStatus());
        assertEquals(NOW, saved.getGeoUpdatedAt());
        assertNotNull(saved.getLatitude());
    }

    @Test
    void failedLookup_doesNotUndoAPositionTheDeviceSentMeanwhile() {
        UUID id = account(GeoStatus.COMPLETED, 0, NOW);
        entityManager.flush();

        assertEquals(0, users.updateGeoEnrichmentFailureStatus(id, GeoStatus.PENDING, 1, "not found"));
        assertEquals(0, users.applyGeoEnrichment(id, 23.85, 90.26, GeoStatus.COMPLETED, NOW));
    }

    @Test
    void lateLocationEvent_doesNotReplaceANewerPosition() {
        UUID id = account(GeoStatus.COMPLETED, 0, null);
        entityManager.flush();
        Instant saved = NOW.plusNanos(123_456_000);
        assertEquals(1, users.applyLocationUpdate(id, 23.85, 90.26, saved, saved));

        Instant yesterday = NOW.minus(Duration.ofDays(1));
        assertEquals(0, users.applyLocationUpdate(id, 22.35, 91.78, yesterday, yesterday.plusMillis(1)));
        assertEquals(0, new BigDecimal("23.85").compareTo(reload(id).getLatitude()));

        // The event of the saved position itself, cut to milliseconds
        Instant sameInMillis = Instant.ofEpochMilli(saved.toEpochMilli());
        assertEquals(1, users.applyLocationUpdate(id, 23.85, 90.26, sameInMillis, sameInMillis.plusMillis(1)));
    }

    private GeoLocation reload(UUID id) {
        entityManager.clear();
        return users.findById(id).orElseThrow().getGeoLocation();
    }

    private UUID account(GeoStatus status, int attempts, Instant claimedAt) {
        GeoLocation town = new GeoLocation();
        town.setCity("Savar");
        town.setGeoStatus(status);
        town.setGeoRetryCount(attempts);
        town.setGeoClaimedAt(claimedAt);
        User user = new User("Test", "User", BloodGroup.A_POSITIVE);
        user.setPassword("not-a-password");
        user.setActive(true);
        user.setGeoLocation(town);
        entityManager.persist(user);
        return user.getId();
    }
}
