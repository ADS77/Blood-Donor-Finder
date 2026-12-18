package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorRecordSync;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationRatingRequest;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRating;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRatingRepository;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Donor and requester rate each other after a confirmed donation. Both ratings
 * appear together: once both have rated, or when the time to rate is over.
 * Until then nothing may give one away, the donor's average included.
 */
@Service
@Slf4j
public class DonationRatingService {

    private static final int MAX_PER_RUN = 500;

    private final DonationRatingRepository ratingRepository;
    private final DonationRecordRepository recordRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final RewardEvents rewardEvents;
    private final DonorRecordSync donorRecordSync;
    private final int daysToRate;

    public DonationRatingService(DonationRatingRepository ratingRepository,
                                 DonationRecordRepository recordRepository,
                                 UserRepository userRepository,
                                 NotificationService notificationService,
                                 RewardEvents rewardEvents,
                                 DonorRecordSync donorRecordSync,
                                 @Value("${app.donation.rating-days:7}") int daysToRate) {
        this.ratingRepository = ratingRepository;
        this.recordRepository = recordRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.rewardEvents = rewardEvents;
        this.donorRecordSync = donorRecordSync;
        this.daysToRate = daysToRate;
    }

    /** The requester rates while confirming, when the donor cannot have rated yet. */
    @Transactional
    public void rateWhileConfirming(DonationRecord donation, int stars, String review) {
        save(DonationRating.byRequester(donation, stars, review));
    }

    @Transactional
    public void rate(UUID raterId, UUID donationId, DonationRatingRequest request) {
        // Locked: two ratings at the same moment must not both miss the other one
        DonationRecord donation = recordRepository.findForUpdateById(donationId)
                .orElseThrow(DonationRatingService::notFound);
        boolean isDonor = raterId.equals(donation.getDonor().getId());
        if (!isDonor && !raterId.equals(donation.getRequester().getId())) {
            log.warn("User={} attempted to rate donation={} of other people", raterId, donationId);
            throw notFound();
        }
        if (!isOpenForRating(donation)) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Ratings are only possible for " + daysToRate + " days after a donation");
        }
        List<DonationRating> existing = ratingRepository.findByDonationId(donationId);
        if (existing.stream().anyMatch(rating -> rating.getRater().getId().equals(raterId))) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "You have already rated this donation");
        }

        DonationRating rating = save(isDonor
                ? DonationRating.byDonor(donation, request.rating(), request.review())
                : DonationRating.byRequester(donation, request.rating(), request.review()));
        if (!existing.isEmpty()) {
            existing.forEach(this::reveal);
            reveal(rating);
        }
    }

    /** Of these donations, the ones this person can still rate. */
    @Transactional(readOnly = true)
    public Set<UUID> findRateable(UUID raterId, List<DonationRecord> donations) {
        Set<UUID> open = donations.stream()
                .filter(this::isOpenForRating)
                .map(DonationRecord::getId)
                .collect(Collectors.toSet());
        if (open.isEmpty()) {
            return open;
        }
        Set<UUID> rated = ratingRepository.findRatedDonationIds(raterId, open);
        return open.stream().filter(id -> !rated.contains(id)).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public List<UUID> findDueForReveal() {
        return ratingRepository.findDonationIdsDueForReveal(
                LocalDateTime.now().minusDays(daysToRate), PageRequest.of(0, MAX_PER_RUN));
    }

    @Transactional
    public void revealAll(UUID donationId) {
        if (recordRepository.findForUpdateById(donationId).isPresent()) {
            ratingRepository.findByDonationId(donationId).forEach(this::reveal);
        }
    }

    private DonationRating save(DonationRating rating) {
        DonationRating saved = ratingRepository.save(rating);
        rewardEvents.record(RewardEventType.RATING_GIVEN, saved.getId());
        return saved;
    }

    private void reveal(DonationRating rating) {
        if (!rating.isHidden()) {
            return;
        }
        rating.reveal(Instant.now());
        rewardEvents.record(RewardEventType.RATING_REVEALED, rating.getId());
        DonationRecord donation = rating.getDonation();
        if (rating.isAboutTheDonor()) {
            donation.setRating(rating.getStars());
            donation.setReview(rating.getComment());
            userRepository.addDonorRating(donation.getDonor().getId(), rating.getStars());
            donorRecordSync.recordChanged(donation.getDonor().getId());
        }
        UUID requestId = donation.getRequest().getId();
        notificationService.notify(rating.getRatee().getId(), NotificationType.RATING_RECEIVED, requestId, Map.of(
                "requestId", requestId.toString(),
                "stars", rating.getStars(),
                "role", rating.isAboutTheDonor() ? "DONOR" : "REQUESTER"));
    }

    private boolean isOpenForRating(DonationRecord donation) {
        return donation.getCreatedAt().isAfter(LocalDateTime.now().minusDays(daysToRate));
    }

    private static AuthException notFound() {
        return new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Donation not found");
    }
}
