package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationConfirmation;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import java.util.List;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationApprovalRequest;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationRatingService;
import java.util.Map;
import com.bd.blooddonorfinder.modules.donation.application.service.LastDonationSync;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatService;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDisputeRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDto;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationServiceImpl;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.application.service.RequestDeadlinePolicy;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Every donor of a multi-unit request completes their own donation, one review at a time. */
@ExtendWith(MockitoExtension.class)
class DonationServiceMultiDonorTest {

    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private DonorAcceptanceRepository donorAcceptanceRepository;
    @Mock
    private DonationRecordRepository donationRecordRepository;
    @Mock
    private BloodRequestSearchRepository bloodRequestSearchRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ChatService chatService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private LastDonationSync lastDonationSync;
    @Mock
    private DonationRatingService donationRatingService;
    @Mock
    private RewardEvents rewardEvents;

    private DonationServiceImpl service;
    private final User requester = user("Requester");
    private final User first = user("First");
    private final User second = user("Second");

    @BeforeEach
    void setUp() {
        service = new DonationServiceImpl(bloodRequestRepository, donorAcceptanceRepository,
                donationRecordRepository, bloodRequestSearchRepository, userRepository,
                chatService, notificationService, new RequestDeadlinePolicy(72, 24, 6, 30),
                lastDonationSync, donationRatingService, rewardEvents, 300);
        lenient().when(donationRecordRepository.save(any(DonationRecord.class))).thenAnswer(invocation -> {
            DonationRecord record = invocation.getArgument(0);
            record.setId(UUID.randomUUID());
            return record;
        });
    }

    @Test
    void markComplete_allowsADonorWhoWasNotTheFirstToAccept() {
        BloodRequest request = acceptedRequest(2, first, second);

        service.markComplete(second.getId(), request.getId(), null);

        assertEquals(RequestStatus.PENDING_APPROVAL, request.getStatus());
        assertEquals(second, request.getAcceptedDonor());
        assertNotNull(request.getDonatedAt());
    }

    @Test
    void markComplete_hidesTheRequestFromSomeoneWhoDidNotAccept() {
        BloodRequest request = acceptedRequest(2, first, second);
        UUID stranger = UUID.randomUUID();

        AuthException error = assertThrows(AuthException.class,
                () -> service.markComplete(stranger, request.getId(), null));

        assertEquals(ErrorCode.REQUEST_NOT_FOUND, error.getErrorCode());
        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
    }

    @Test
    void markComplete_rejectsAWithdrawnDonor() {
        BloodRequest request = acceptedRequest(2, first, second);
        acceptance(request, second).withdraw("busy");

        assertThrows(AuthException.class, () -> service.markComplete(second.getId(), request.getId(), null));

        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
    }

    @Test
    void markComplete_doesNotReplaceAnotherDonorsClaimUnderReview() {
        BloodRequest request = acceptedRequest(2, first, second);
        service.markComplete(first.getId(), request.getId(), null);

        assertThrows(AuthException.class, () -> service.markComplete(second.getId(), request.getId(), null));

        assertEquals(first, request.getAcceptedDonor());
    }

    @Test
    void approve_reopensForTheOtherDonorAndFulfilsAfterTheLastOne() {
        BloodRequest request = acceptedRequest(2, first, second);

        service.markComplete(second.getId(), request.getId(), null);
        DonationDto firstApproval = service.approve(requester.getId(), request.getId(), null);

        assertEquals(second.getId(), firstApproval.donorId());
        verify(lastDonationSync).donationRecorded(second.getId());
        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
        assertEquals(AcceptanceStatus.DONATED, acceptance(request, second).getStatus());
        assertEquals(first, request.getAcceptedDonor());
        assertNull(request.getDonatedAt());
        assertNull(request.getCompletionRequestedAt());
        verify(chatService, never()).closeChatsForRequest(any());

        service.markComplete(first.getId(), request.getId(), null);
        service.approve(requester.getId(), request.getId(), null);

        assertEquals(RequestStatus.FULFILLED, request.getStatus());
        assertNotNull(request.getCompletedAt());
        verify(chatService).closeChatsForRequest(request.getId());
        ArgumentCaptor<DonationRecord> records = ArgumentCaptor.forClass(DonationRecord.class);
        verify(donationRecordRepository, times(2)).save(records.capture());
        assertEquals(second, records.getAllValues().get(0).getDonor());
        assertEquals(first, records.getAllValues().get(1).getDonor());
    }

    @Test
    void onlyARequesterWhoConfirmsEarnsTheirPoints() {
        BloodRequest confirmed = acceptedRequest(1, first);
        service.markComplete(first.getId(), confirmed.getId(), null);
        Instant claimedAt = confirmed.getCompletionRequestedAt();
        service.approve(requester.getId(), confirmed.getId(), null);

        verify(rewardEvents).record(RewardEventType.CLAIM_ANSWERED, confirmed.getId(), claimedAt);
        verify(rewardEvents).record(RewardEventType.REQUEST_COMPLETED, confirmed.getId());

        BloodRequest ignored = acceptedRequest(1, second);
        service.markComplete(second.getId(), ignored.getId(), null);
        service.autoApprove(ignored.getId());

        verify(rewardEvents, never()).record(eq(RewardEventType.CLAIM_ANSWERED), eq(ignored.getId()), any());
        verify(rewardEvents, never()).record(RewardEventType.REQUEST_COMPLETED, ignored.getId());
        verify(rewardEvents, times(2)).record(eq(RewardEventType.DONATION_CONFIRMED), any());
        ArgumentCaptor<DonationRecord> records = ArgumentCaptor.forClass(DonationRecord.class);
        verify(donationRecordRepository, times(2)).save(records.capture());
        assertEquals(List.of(DonationConfirmation.REQUESTER, DonationConfirmation.AUTOMATIC),
                records.getAllValues().stream().map(DonationRecord::getConfirmation).toList());
    }

    @Test
    void approve_doesNotGiveTheRatingAway() {
        BloodRequest request = acceptedRequest(1, first);
        service.markComplete(first.getId(), request.getId(), null);
        DonationApprovalRequest body = new DonationApprovalRequest();
        body.setRating(2);
        body.setReview("Came late");

        service.approve(requester.getId(), request.getId(), body);

        ArgumentCaptor<DonationRecord> record = ArgumentCaptor.forClass(DonationRecord.class);
        verify(donationRecordRepository).save(record.capture());
        assertNull(record.getValue().getRating());
        assertNull(record.getValue().getReview());
        verify(donationRatingService).rateWhileConfirming(record.getValue(), 2, "Came late");
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.captor();
        verify(notificationService).notify(eq(first.getId()), eq(NotificationType.DONATION_APPROVED), any(), payload.capture());
        assertFalse(payload.getValue().containsKey("rating"));
    }

    @Test
    void markComplete_rejectsASecondDonationFromTheSameDonor() {
        BloodRequest request = acceptedRequest(2, first, second);
        service.markComplete(first.getId(), request.getId(), null);
        service.approve(requester.getId(), request.getId(), null);

        assertThrows(AuthException.class, () -> service.markComplete(first.getId(), request.getId(), null));

        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
    }

    @Test
    void approve_reopensSearchWhenAnotherDonorIsMissing() {
        BloodRequest request = acceptedRequest(2, first, second);
        service.markComplete(first.getId(), request.getId(), null);
        DonorAcceptance withdrawn = acceptance(request, second);
        withdrawn.withdraw("busy");
        request.releaseDonor(withdrawn);

        service.approve(requester.getId(), request.getId(), null);

        assertEquals(RequestStatus.PENDING, request.getStatus());
        assertEquals(1, request.getRemainingUnits());
        assertNull(request.getAcceptedDonor());
        verify(bloodRequestSearchRepository).updateStatus(request.getId().toString(), "PENDING");
    }

    @Test
    void approve_fulfilsALegacyRequestThatHasNoAcceptanceRows() {
        BloodRequest request = acceptedRequest(3);
        request.setAcceptedDonor(first);

        service.markComplete(first.getId(), request.getId(), null);
        service.approve(requester.getId(), request.getId(), null);

        assertEquals(RequestStatus.FULFILLED, request.getStatus());
    }

    @Test
    void approve_isRefusedForAnyoneButTheRequester() {
        BloodRequest request = acceptedRequest(2, first, second);
        service.markComplete(first.getId(), request.getId(), null);

        assertThrows(AuthException.class, () -> service.approve(second.getId(), request.getId(), null));

        assertEquals(RequestStatus.PENDING_APPROVAL, request.getStatus());
        verify(donationRecordRepository, never()).save(any());
    }

    @Test
    void autoApprove_settlesOnceAndIgnoresARequestAlreadyResolved() {
        BloodRequest request = acceptedRequest(2, first, second);
        service.markComplete(first.getId(), request.getId(), null);

        service.autoApprove(request.getId());
        service.autoApprove(request.getId());

        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
        verify(donationRecordRepository, times(1)).save(any());
    }

    @Test
    void adminReject_removesOnlyThatDonorFromAMultiDonorRequest() {
        BloodRequest request = disputedBy(acceptedRequest(2, first, second));

        DonationDto rejected = service.adminResolve(request.getId(), false, "no proof");

        assertEquals(first.getId(), rejected.donorId());
        assertEquals(RequestStatus.PENDING, request.getStatus());
        assertEquals(AcceptanceStatus.WITHDRAWN, acceptance(request, first).getStatus());
        assertEquals(second, request.getAcceptedDonor());
        assertEquals(1, request.getActiveAcceptedCount());
        assertNull(request.getDisputeReason());
        assertEquals("no proof", request.getAdminNote());
        verify(donationRecordRepository, never()).save(any());
        verify(chatService).closeChat(request.getId(), first.getId());
        verify(chatService, never()).closeChatsForRequest(any());
        verify(notificationService).notify(first.getId(), NotificationType.DISPUTE_RESOLVED, request.getId(),
                resolution(request, "DONOR", "REJECTED"));
        verify(notificationService).notify(requester.getId(), NotificationType.DISPUTE_RESOLVED, request.getId(),
                resolution(request, "REQUESTER", "REJECTED"));
    }

    @Test
    void firstDonor_canDonateWhileOtherUnitsStillNeedDonors() {
        BloodRequest request = acceptedRequest(4, first);
        request.setStatus(RequestStatus.PENDING);
        request.setExpiresAt(LocalDateTime.now().minusHours(1));

        service.markComplete(first.getId(), request.getId(), null);
        assertEquals(RequestStatus.PENDING_APPROVAL, request.getStatus());
        service.approve(requester.getId(), request.getId(), null);

        assertEquals(RequestStatus.PENDING, request.getStatus());
        assertEquals(AcceptanceStatus.DONATED, acceptance(request, first).getStatus());
        assertEquals(3, request.getRemainingUnits());
        assertNull(request.getAcceptedDonor());
        assertTrue(request.getExpiresAt().isAfter(LocalDateTime.now().plusHours(5)));
    }

    @Test
    void adminReject_keepsSearchingWhenTheOnlyDonorOfSeveralUnitsIsRejected() {
        BloodRequest request = acceptedRequest(4, first);
        request.setStatus(RequestStatus.PENDING);
        disputedBy(request);

        service.adminResolve(request.getId(), false, null);

        assertEquals(RequestStatus.PENDING, request.getStatus());
        assertEquals(4, request.getRemainingUnits());
    }

    @ParameterizedTest
    @EnumSource(value = RequestStatus.class, names = {"DISPUTED", "FULFILLED", "CANCELLED", "EXPIRED"})
    void markComplete_isRefusedWhenTheRequestIsDisputedOrOver(RequestStatus status) {
        BloodRequest request = acceptedRequest(1, first);
        request.setStatus(status);

        assertThrows(AuthException.class, () -> service.markComplete(first.getId(), request.getId(), null));

        assertEquals(status, request.getStatus());
    }

    @Test
    void adminReject_cancelsASingleDonorRequest() {
        BloodRequest request = disputedBy(acceptedRequest(1, first));

        service.adminResolve(request.getId(), false, null);

        assertEquals(RequestStatus.CANCELLED, request.getStatus());
        verify(chatService).closeChatsForRequest(request.getId());
    }

    @Test
    void adminApprove_settlesTheDisputedDonation() {
        BloodRequest request = disputedBy(acceptedRequest(2, first, second));

        service.adminResolve(request.getId(), true, null);

        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
        assertEquals(second, request.getAcceptedDonor());
        assertEquals(AcceptanceStatus.DONATED, acceptance(request, first).getStatus());
        verify(notificationService).notify(eq(requester.getId()), eq(NotificationType.DISPUTE_RESOLVED),
                eq(request.getId()), any());
        verify(notificationService, never()).notify(eq(first.getId()), eq(NotificationType.DISPUTE_RESOLVED),
                any(), any());
    }

    private static Map<String, Object> resolution(BloodRequest request, String role, String resolution) {
        return Map.of("requestId", request.getId().toString(), "role", role, "resolution", resolution,
                "requestStatus", request.getStatus().name(), "note", "no proof");
    }

    private BloodRequest disputedBy(BloodRequest request) {
        service.markComplete(first.getId(), request.getId(), null);
        DonationDisputeRequest body = new DonationDisputeRequest();
        body.setReason("never arrived");
        service.dispute(requester.getId(), request.getId(), body);
        assertEquals(RequestStatus.DISPUTED, request.getStatus());
        return request;
    }

    private BloodRequest acceptedRequest(int units, User... donors) {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.values()[0]);
        request.setRequiredQuantity(units);
        request.setStatus(RequestStatus.ACCEPTED);
        Instant acceptedAt = Instant.now().minusSeconds(3600);
        for (User donor : donors) {
            DonorAcceptance acceptance = DonorAcceptance.create(request, donor);
            acceptedAt = acceptedAt.plusSeconds(60);
            acceptance.setAcceptedAt(acceptedAt);
            request.addAcceptance(acceptance);
        }
        lenient().when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        lenient().when(donorAcceptanceRepository.findByRequestIdAndDonorId(any(), any())).thenAnswer(invocation ->
                request.getAcceptances().stream()
                        .filter(a -> a.getDonor().getId().equals(invocation.getArgument(1)))
                        .findFirst());
        return request;
    }

    private static DonorAcceptance acceptance(BloodRequest request, User donor) {
        return request.getAcceptances().stream()
                .filter(a -> a.getDonor().equals(donor)).findFirst().orElseThrow();
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        user.setLastName("User");
        return user;
    }
}
