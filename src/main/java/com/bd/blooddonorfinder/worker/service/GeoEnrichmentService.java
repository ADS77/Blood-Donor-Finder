package com.bd.blooddonorfinder.worker.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserGeoEnrichedEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Finds coordinates for accounts that only named their town.
 *
 * <p>Claiming an account and recording the outcome are short transactions of
 * their own. The call to the map service runs between them, so a slow map
 * service never holds a database connection or a row lock.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GeoEnrichmentService {

    /** Tried at every run of the worker; enough for a short hiccup of the map service. */
    static final int QUICK_ATTEMPTS = 3;
    /** With the slow attempts this covers about two days, so an outage does not use them all up. */
    static final int MAX_ATTEMPTS = 10;
    private static final Duration SLOW_RETRY_INTERVAL = Duration.ofHours(6);
    /** A claim this old belongs to an instance that stopped, or to an event that got lost. */
    private static final Duration ABANDONED_AFTER = Duration.ofMinutes(30);

    private final UserRepository userRepository;
    private final PlaceLocator placeLocator;
    private final GenericKafkaEventProducer eventProducer;

    public List<UUID> findDue(int limit) {
        Instant now = Instant.now();
        return userRepository.findDueForGeoEnrichment(QUICK_ATTEMPTS, now.minus(SLOW_RETRY_INTERVAL),
                now.minus(ABANDONED_AFTER), PageRequest.of(0, limit));
    }

    /** Must not be called inside a transaction: the claim has to be visible before the lookup starts. */
    public void enrich(UUID userId) {
        Instant now = Instant.now();
        if (userRepository.claimForGeoEnrichment(userId, now, now.minus(ABANDONED_AFTER)) == 0) {
            log.debug("Nothing to look up, or another instance is on it: userId={}", userId);
            return;
        }
        Optional<User> user = userRepository.findById(userId);
        if (user.isEmpty() || user.get().getGeoLocation() == null) {
            return;
        }
        lookUp(user.get());
    }

    private void lookUp(User user) {
        Optional<PlaceLocator.Coordinates> area = placeLocator.locateArea(user.getGeoLocation());
        if (area.isEmpty()) {
            recordFailure(user.getId(), user.getGeoLocation(), "The map service found no coordinates");
            return;
        }
        // If this event gets lost the claim goes stale, and the worker starts over
        eventProducer.publishEvent(UserGeoEnrichedEvent.from(
                user, area.get().latitude(), area.get().longitude()));
    }

    private void recordFailure(UUID userId, GeoLocation location, String reason) {
        int attempts = location.getGeoRetryCount() + 1;
        GeoStatus next = attempts >= MAX_ATTEMPTS ? GeoStatus.FAILED : GeoStatus.PENDING;
        userRepository.updateGeoEnrichmentFailureStatus(userId, next, attempts, reason);
        log.warn("Coordinates not found, attempt {}/{}: userId={}, next status {}",
                attempts, MAX_ATTEMPTS, userId, next);
    }
}
