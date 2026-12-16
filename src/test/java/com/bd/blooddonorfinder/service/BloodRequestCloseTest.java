package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestServiceImpl;
import com.bd.blooddonorfinder.modules.request.application.service.RequestDeadlinePolicy;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/** Cancelling and expiring end a request for everyone involved, not only for the requester. */
@ExtendWith(MockitoExtension.class)
class BloodRequestCloseTest {

    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private DonorAcceptanceRepository donorAcceptanceRepository;
    @Mock
    private InvitationRepository invitationRepository;
    @Mock
    private RequestScheduleRepository scheduleRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ChatService chatService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BloodRequestSearchRepository bloodRequestSearchRepository;
    @Spy
    private RequestDeadlinePolicy deadlinePolicy = new RequestDeadlinePolicy(72, 24, 6, 30);
    @Mock
    private BlockService blockService;
    @Mock
    private DonorCommitments donorCommitments;
    @Spy
    private DonationGap donationGap = new DonationGap(90);
    @InjectMocks
    private BloodRequestServiceImpl service;

    private final User requester = user("Rahim");
    private final User first = user("First");
    private final User second = user("Second");
    private BloodRequest request;

    @BeforeEach
    void setUp() {
        request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(2);
        request.setStatus(RequestStatus.PENDING);
        request.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        lenient().when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
    }

    @Test
    void cancel_afterDonorsAcceptedNotifiesEachOfThemAndClosesTheirChats() {
        accept(first);
        accept(second);
        request.setStatus(RequestStatus.ACCEPTED);

        service.cancelRequest(requester.getId(), request.getId());

        assertEquals(RequestStatus.CANCELLED, request.getStatus());
        verify(chatService).closeChatsForRequest(request.getId());
        verify(invitationRepository).withdrawAllPendingForRequest(request.getId());
        for (User donor : new User[]{first, second}) {
            Map<String, Object> payload = payloadSentTo(donor, NotificationType.REQUEST_CLOSED);
            assertEquals("CANCELLED", payload.get("reason"));
            assertEquals("Rahim", payload.get("requesterName"));
        }
        verifyNoMoreInteractions(notificationService);
    }

    @Test
    void cancel_leavesOutDonorsWhoWithdrewOrAlreadyDonated() {
        accept(first).withdraw("busy");
        accept(second).markDonated(Instant.now());

        service.cancelRequest(requester.getId(), request.getId());

        assertEquals(RequestStatus.CANCELLED, request.getStatus());
        verifyNoInteractions(notificationService);
    }

    @Test
    void cancel_notifiesTheDonorOfARequestWithoutAcceptanceRows() {
        request.setAcceptedDonor(first);
        request.setStatus(RequestStatus.ACCEPTED);

        service.cancelRequest(requester.getId(), request.getId());

        payloadSentTo(first, NotificationType.REQUEST_CLOSED);
    }

    @ParameterizedTest
    @EnumSource(value = RequestStatus.class, names = {"PENDING", "ACCEPTED"}, mode = EnumSource.Mode.EXCLUDE)
    void cancel_isRefusedOnceADonationIsReportedOrTheRequestIsOver(RequestStatus status) {
        request.setStatus(status);

        AuthException error = assertThrows(AuthException.class,
                () -> service.cancelRequest(requester.getId(), request.getId()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        assertEquals(status, request.getStatus());
        verifyNoInteractions(chatService, notificationService);
    }

    @Test
    void cancel_byAnyoneElseReadsAsNotFound() {
        accept(first);

        AuthException error = assertThrows(AuthException.class,
                () -> service.cancelRequest(first.getId(), request.getId()));

        assertEquals(ErrorCode.REQUEST_NOT_FOUND, error.getErrorCode());
        assertEquals(RequestStatus.PENDING, request.getStatus());
    }

    @Test
    void expire_notifiesTheRequesterAndWaitingDonorsAndClosesChats() {
        accept(first);

        assertTrue(service.expireRequest(request.getId()));

        assertEquals(RequestStatus.EXPIRED, request.getStatus());
        verify(chatService).closeChatsForRequest(request.getId());
        verify(invitationRepository).expireAllPendingForRequest(request.getId());
        assertEquals("EXPIRED", payloadSentTo(first, NotificationType.REQUEST_CLOSED).get("reason"));
        payloadSentTo(requester, NotificationType.REQUEST_EXPIRED);
    }

    @Test
    void expire_skipsARequestThatWasFilledOrExtendedInTheMeantime() {
        request.setStatus(RequestStatus.ACCEPTED);
        assertFalse(service.expireRequest(request.getId()));

        request.setStatus(RequestStatus.PENDING);
        request.setExpiresAt(LocalDateTime.now().plusHours(1));
        assertFalse(service.expireRequest(request.getId()));

        assertEquals(RequestStatus.PENDING, request.getStatus());
        verifyNoInteractions(chatService, notificationService);
    }

    @Test
    void withdraw_closesOnlyThatDonorsChatAndRemovesTheirAppointment() {
        DonorAcceptance acceptance = accept(first);
        accept(second);
        lenient().when(donorAcceptanceRepository.findByRequestIdAndDonorId(request.getId(), first.getId()))
                .thenReturn(Optional.of(acceptance));

        service.withdrawAcceptance(request.getId(), first.getId(), "busy");

        verify(chatService).closeChat(request.getId(), first.getId());
        verifyNoMoreInteractions(chatService);
        verify(scheduleRepository).deleteByRequestIdAndDonorId(request.getId(), first.getId());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payloadSentTo(User recipient, NotificationType type) {
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).notify(eq(recipient.getId()), eq(type), eq(request.getId()), payload.capture());
        return payload.getValue();
    }

    private DonorAcceptance accept(User donor) {
        DonorAcceptance acceptance = DonorAcceptance.create(request, donor);
        request.addAcceptance(acceptance);
        return acceptance;
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        user.setLastName("User");
        return user;
    }
}
