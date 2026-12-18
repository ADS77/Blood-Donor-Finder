package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorRecordSync;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationRatingRequest;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationRatingService;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRating;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRatingRepository;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Nobody learns their rating before they rated too, or before the time to rate is over. */
@ExtendWith(MockitoExtension.class)
class DonationRatingServiceTest {

    @Mock
    private DonationRatingRepository ratingRepository;
    @Mock
    private DonationRecordRepository recordRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private RewardEvents rewardEvents;

    private DonationRatingService service;
    private final User donor = user();
    private final User requester = user();
    private final DonationRecord donation = new DonationRecord();
    private final List<DonationRating> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new DonationRatingService(ratingRepository, recordRepository, userRepository, notificationService, rewardEvents, mock(DonorRecordSync.class), 7);
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        donation.setId(UUID.randomUUID());
        donation.setRequest(request);
        donation.setDonor(donor);
        donation.setRequester(requester);
        donation.setCreatedAt(LocalDateTime.now());
        lenient().when(recordRepository.findForUpdateById(donation.getId())).thenReturn(Optional.of(donation));
        lenient().when(ratingRepository.findByDonationId(donation.getId())).thenAnswer(call -> List.copyOf(saved));
        lenient().when(ratingRepository.save(any())).thenAnswer(call -> {
            saved.add(call.getArgument(0));
            return call.getArgument(0);
        });
    }

    @Test
    void firstRating_staysHidden() {
        service.rateWhileConfirming(donation, 2, "Came late");

        assertTrue(saved.get(0).isHidden());
        assertNull(donation.getRating());
        verifyNoInteractions(userRepository, notificationService);
        // Points for the stars would tell the donor about them
        verify(rewardEvents, never()).record(eq(RewardEventType.RATING_REVEALED), any());
    }

    @Test
    void secondRating_revealsBoth() {
        service.rateWhileConfirming(donation, 5, "Thank you");

        service.rate(donor.getId(), donation.getId(), new DonationRatingRequest(4, null));

        assertTrue(saved.stream().noneMatch(DonationRating::isHidden));
        assertEquals(5, donation.getRating());
        assertEquals("Thank you", donation.getReview());
        // The donor's average only counts what the requester gave
        verify(userRepository, times(1)).addDonorRating(donor.getId(), 5);
        verify(rewardEvents, times(2)).record(eq(RewardEventType.RATING_REVEALED), any());
        verify(notificationService).notify(eq(donor.getId()), eq(NotificationType.RATING_RECEIVED), any(), any());
        verify(notificationService).notify(eq(requester.getId()), eq(NotificationType.RATING_RECEIVED), any(), any());
    }

    @Test
    void unansweredRating_isRevealedOnce() {
        service.rateWhileConfirming(donation, 3, null);

        service.revealAll(donation.getId());
        service.revealAll(donation.getId());

        verify(userRepository, times(1)).addDonorRating(donor.getId(), 3);
    }

    @Test
    void nobodyRatesTwice() {
        service.rate(donor.getId(), donation.getId(), new DonationRatingRequest(4, null));

        assertThrows(AuthException.class,
                () -> service.rate(donor.getId(), donation.getId(), new DonationRatingRequest(1, null)));
        assertEquals(1, saved.size());
    }

    @Test
    void lateRating_isRefused() {
        donation.setCreatedAt(LocalDateTime.now().minusDays(8));

        assertThrows(AuthException.class,
                () -> service.rate(donor.getId(), donation.getId(), new DonationRatingRequest(1, null)));
        assertTrue(saved.isEmpty());
        assertTrue(service.findRateable(donor.getId(), List.of(donation)).isEmpty());
    }

    @Test
    void stranger_doesNotLearnThatTheDonationExists() {
        AuthException error = assertThrows(AuthException.class,
                () -> service.rate(UUID.randomUUID(), donation.getId(), new DonationRatingRequest(5, null)));

        assertEquals(ErrorCode.REQUEST_NOT_FOUND, error.getErrorCode());
    }

    @Test
    void rateable_leavesOutWhatThePersonAlreadyRated() {
        Set<UUID> donationIds = Set.of(donation.getId());
        when(ratingRepository.findRatedDonationIds(donor.getId(), donationIds)).thenReturn(Set.of(), donationIds);

        assertEquals(donationIds, service.findRateable(donor.getId(), List.of(donation)));
        assertTrue(service.findRateable(donor.getId(), List.of(donation)).isEmpty());
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }
}
