package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestServiceImpl;
import com.bd.blooddonorfinder.modules.request.application.service.RequestDeadlinePolicy;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.doThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Acceptance is a blood-request transition only. These tests pin down that the
 * accept use case owns no chat state and that chat availability is advertised
 * as a capability the client can act on later.
 */
@ExtendWith(MockitoExtension.class)
class BloodRequestServiceAcceptTest {

    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private DonorAcceptanceRepository donorAcceptanceRepository;
    @Mock
    private InvitationRepository invitationRepository;
    @Mock
    private RequestScheduleRepository scheduleRepository;
    @Mock
    private ChatService chatService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BloodRequestSearchRepository bloodRequestSearchRepository;

    @Mock
    private BlockService blockService;
    @Mock
    private DonorCommitments donorCommitments;

    private BloodRequestServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BloodRequestServiceImpl(bloodRequestRepository, donorAcceptanceRepository, invitationRepository, scheduleRepository, userRepository, chatService, notificationService, bloodRequestSearchRepository,
                new RequestDeadlinePolicy(72, 24, 6, 30),
                blockService, new DonationGap(90), donorCommitments);
    }

    @Test
    void accept_readsAsNotFoundWhenEitherBlockedTheOther() {
        User requester = user("Requester");
        User donor = user("Donor");
        BloodRequest request = request(requester, RequestStatus.PENDING, 1);
        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        when(blockService.isBlockedBetween(donor.getId(), requester.getId())).thenReturn(true);

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals(ErrorCode.REQUEST_NOT_FOUND, error.getErrorCode());
        verify(donorAcceptanceRepository, never()).save(any());
    }

    @Test
    void accept_claimsRequestAndAdvertisesChatWithoutCreatingIt() {
        User requester = user("Requester");
        User donor = user("Donor");
        BloodRequest request = request(requester, RequestStatus.PENDING, 1); // 1 unit needed

        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        when(donorAcceptanceRepository.existsByRequestIdAndDonorIdAndStatus(
                request.getId(), donor.getId(), AcceptanceStatus.ACTIVE)).thenReturn(false);
        when(donorAcceptanceRepository.save(any(DonorAcceptance.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bloodRequestRepository.save(any(BloodRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RestApiResponse<BloodRequestViewDto> response = service.acceptRequest(request.getId(), donor.getId());

        BloodRequestViewDto view = response.getSuccess().getData();
        // With 1 unit needed and 1 acceptance, request should be fully met (ACCEPTED)
        assertEquals(RequestStatus.ACCEPTED.name(), view.status());
        assertEquals(donor.getId(), view.acceptedDonorId());
        assertTrue(view.chatAvailable());
        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
        assertEquals(donor, request.getAcceptedDonor());

        // The acceptance event points at the request, not at a chat that does
        // not exist yet. Chat creation is now an explicit chat-API operation.
        verify(notificationService).notify(eq(requester.getId()), eq(NotificationType.REQUEST_ACCEPTED),
                eq(request.getId()), anyMap());
        verify(donorAcceptanceRepository).save(any(DonorAcceptance.class));
    }

    @Test
    void accept_refusesADonorWhoseBloodThePatientCannotReceive() {
        User donor = user("Donor");
        donor.setBloodGroup(BloodGroup.B_POSITIVE);
        BloodRequest request = request(user("Requester"), RequestStatus.PENDING, 1); // needs A+
        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        assertEquals("Your blood group (B+) cannot be given to a patient who needs A+.", error.getMessage());
        verify(donorAcceptanceRepository, never()).save(any());
    }

    @Test
    void accept_asksForTheBloodGroupWhenItIsUnknown() {
        User donor = user("Donor");
        donor.setBloodGroup(null);
        BloodRequest request = request(user("Requester"), RequestStatus.PENDING, 1);
        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals("Add your blood group to your profile before accepting requests.", error.getMessage());
        verify(donorAcceptanceRepository, never()).save(any());
    }

    @Test
    void accept_rejectsUnverifiedDonor() {
        User donor = user("Donor");
        donor.setIsVerified(false);
        BloodRequest request = request(user("Requester"), RequestStatus.PENDING, 1);
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals(ErrorCode.USER_NOT_VERIFIED, error.getErrorCode());
        verifyNoInteractions(notificationService);
    }

    @Test
    void accept_rejectsADonorWhoIsStillRestingAndSaysUntilWhen() {
        User donor = user("Donor");
        donor.setLastDonationDate(LocalDateTime.now().minusDays(89));
        BloodRequest request = request(user("Requester"), RequestStatus.PENDING, 1);
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        assertTrue(error.getMessage().contains(String.valueOf(LocalDate.now().plusDays(1).getYear())));
        verify(donorAcceptanceRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    void accept_rejectsADonorWhoIsHelpingAnotherRequest() {
        User donor = user("Donor");
        BloodRequest request = request(user("Requester"), RequestStatus.PENDING, 1);
        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        doThrow(new AuthException(ErrorCode.INVALID_REQUEST, "busy")).when(donorCommitments).requireFree(donor.getId());

        assertThrows(AuthException.class, () -> service.acceptRequest(request.getId(), donor.getId()));

        verify(donorAcceptanceRepository, never()).save(any());
        assertEquals(RequestStatus.PENDING, request.getStatus());
    }

    @Test
    void accept_rejectsWhenDonorAlreadyAccepted() {
        User requester = user("Requester");
        User donor = user("Donor");
        BloodRequest request = request(requester, RequestStatus.PENDING, 2); // 2 units needed

        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        // This donor has already accepted
        when(donorAcceptanceRepository.existsByRequestIdAndDonorIdAndStatus(
                request.getId(), donor.getId(), AcceptanceStatus.ACTIVE)).thenReturn(true);

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verify(notificationService, never()).notify(any(), any(), any(), anyMap());
    }

    @Test
    void accept_rejectsWhenRequestFullyMet() {
        User requester = user("Requester");
        User donor = user("Donor");
        BloodRequest request = request(requester, RequestStatus.PENDING, 1);
        // Simulate already has 1 acceptance (fully met)
        request.setActiveAcceptedCount(1);

        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        when(donorAcceptanceRepository.existsByRequestIdAndDonorIdAndStatus(
                request.getId(), donor.getId(), AcceptanceStatus.ACTIVE)).thenReturn(false);

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), donor.getId()));

        assertEquals(ErrorCode.REQUEST_ALREADY_ACCEPTED, error.getErrorCode());
        verify(notificationService, never()).notify(any(), any(), any(), anyMap());
    }

    @Test
    void accept_doesNotReportChatForCancelledRequest() {
        User requester = user("Requester");
        BloodRequest request = request(requester, RequestStatus.CANCELLED, 1);

        assertFalse(BloodRequestViewDto.from(request).chatAvailable());
    }

    @Test
    void accept_allowsMultipleDonorsForMultiUnitRequest() {
        User requester = user("Requester");
        User donor = user("Donor");
        BloodRequest request = request(requester, RequestStatus.PENDING, 3); // 3 units needed, 0 accepted

        when(userRepository.findByIdForUpdate(donor.getId())).thenReturn(Optional.of(donor));
        when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        when(donorAcceptanceRepository.existsByRequestIdAndDonorIdAndStatus(
                request.getId(), donor.getId(), AcceptanceStatus.ACTIVE)).thenReturn(false);
        when(donorAcceptanceRepository.save(any(DonorAcceptance.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bloodRequestRepository.save(any(BloodRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RestApiResponse<BloodRequestViewDto> response = service.acceptRequest(request.getId(), donor.getId());

        BloodRequestViewDto view = response.getSuccess().getData();
        // With 3 units needed and 1 acceptance, request should still be PENDING
        assertEquals(RequestStatus.PENDING.name(), view.status());
        assertEquals(1, view.acceptedCount());
        assertEquals(2, view.remainingUnits());
        assertTrue(view.chatAvailable()); // Chat available once at least 1 donor accepts
    }

    private static BloodRequest request(User requester, RequestStatus status, int requiredQuantity) {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setStatus(status);
        request.setRequiredQuantity(requiredQuantity);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setActiveAcceptedCount(0);
        return request;
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        user.setLastName("User");
        user.setIsVerified(true);
        user.setBloodGroup(BloodGroup.A_POSITIVE);
        return user;
    }
}
