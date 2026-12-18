package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestServiceImpl;
import com.bd.blooddonorfinder.modules.request.application.service.RequestDeadlinePolicy;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestScope;
import com.bd.blooddonorfinder.payload.request.BloodRequestQuery;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BloodRequestWithdrawTest {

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

    private final User first = user();
    private final User second = user();
    private BloodRequest request;

    @BeforeEach
    void setUp() {
        request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(user());
        request.setRequiredQuantity(2);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setStatus(RequestStatus.ACCEPTED);
        for (User donor : new User[]{first, second}) {
            DonorAcceptance acceptance = DonorAcceptance.create(request, donor);
            acceptance.setAcceptedAt(Instant.now());
            request.addAcceptance(acceptance);
            lenient().when(donorAcceptanceRepository.findByRequestIdAndDonorId(request.getId(), donor.getId()))
                    .thenReturn(Optional.of(acceptance));
        }
        lenient().when(bloodRequestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
    }

    @Test
    void withdraw_handsTheRequestOverToTheRemainingDonor() {
        service.withdrawAcceptance(request.getId(), first.getId(), "busy");

        assertEquals(second, request.getAcceptedDonor());
        assertEquals(RequestStatus.PENDING, request.getStatus());
        assertEquals(1, request.getActiveAcceptedCount());
    }

    @Test
    void withdraw_restartsTheDeadlineSoTheRemainingDonorIsNotExpiredAtOnce() {
        request.setUrgency(RequestUrgency.CRITICAL);
        request.setExpiresAt(LocalDateTime.now().minusHours(1));

        service.withdrawAcceptance(request.getId(), first.getId(), "busy");

        assertEquals(RequestStatus.PENDING, request.getStatus());
        assertTrue(request.getExpiresAt().isAfter(LocalDateTime.now().plusHours(5)));
    }

    @Test
    void reviewedRequest_stillTakesDonorsForItsOpenUnits() {
        request.setRequiredQuantity(3);
        request.claimCompletion(first, Instant.now(), null, Instant.now());
        User third = user();
        third.setIsVerified(true);
        when(userRepository.findByIdForUpdate(third.getId())).thenReturn(Optional.of(third));
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        assertEquals("PENDING", service.getRequest(request.getId(), third.getId()).status());
        service.acceptRequest(request.getId(), third.getId());

        assertEquals(RequestStatus.PENDING_APPROVAL, request.getStatus());
        assertEquals(first, request.getAcceptedDonor());
        assertEquals(3, request.getActiveAcceptedCount());
        assertThrows(AuthException.class,
                () -> service.getRequest(request.getId(), UUID.randomUUID()));
    }

    @Test
    void accept_restartsTheDeadline() {
        request.setRequiredQuantity(4);
        request.setStatus(RequestStatus.PENDING);
        request.setUrgency(RequestUrgency.CRITICAL);
        request.setExpiresAt(LocalDateTime.now().plusMinutes(30));
        User third = user();
        third.setIsVerified(true);
        when(userRepository.findByIdForUpdate(third.getId())).thenReturn(Optional.of(third));

        service.acceptRequest(request.getId(), third.getId());

        assertTrue(request.getExpiresAt().isAfter(LocalDateTime.now().plusHours(5)));
    }

    @Test
    void withdraw_isRefusedWhileTheDonorsOwnDonationIsUnderReview() {
        request.claimCompletion(first, Instant.now(), null, Instant.now());

        assertThrows(AuthException.class,
                () -> service.withdrawAcceptance(request.getId(), first.getId(), "busy"));

        assertEquals(2, request.getActiveAcceptedCount());
    }

    @Test
    void withdraw_byAnotherDonorKeepsTheReviewRunning() {
        request.claimCompletion(first, Instant.now(), null, Instant.now());

        service.withdrawAcceptance(request.getId(), second.getId(), "busy");

        assertEquals(RequestStatus.PENDING_APPROVAL, request.getStatus());
        assertEquals(first, request.getAcceptedDonor());
    }

    @Test
    void getRequest_isVisibleToEveryDonorButNotToStrangers() {
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        assertEquals(request.getId(), service.getRequest(request.getId(), second.getId()).id());
        AuthException error = assertThrows(AuthException.class,
                () -> service.getRequest(request.getId(), UUID.randomUUID()));
        assertEquals(ErrorCode.REQUEST_NOT_FOUND, error.getErrorCode());
    }

    @Test
    void openRequest_hidesDonorsFromStrangersButNotFromParticipants() {
        service.withdrawAcceptance(request.getId(), first.getId(), "busy");
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));
        when(bloodRequestRepository.searchAcceptingDonors(any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(request)));
        User strangerUser = user();
        UUID stranger = strangerUser.getId();
        when(userRepository.findById(stranger)).thenReturn(Optional.of(strangerUser));

        BloodRequestViewDto seenByStranger = service.getRequest(request.getId(), stranger);
        assertNull(seenByStranger.acceptedDonorId());
        assertTrue(seenByStranger.acceptances().isEmpty());
        assertEquals(1, seenByStranger.acceptedCount());
        BloodRequestQuery open = new BloodRequestQuery(BloodRequestScope.OPEN, null, null, null);
        assertTrue(service.listRequests(stranger, open, 0, 10).data().get(0).acceptances().isEmpty());

        assertEquals(1, service.getRequest(request.getId(), second.getId()).acceptances().size());
        assertEquals(second.getId(),
                service.getRequest(request.getId(), request.getRequester().getId()).acceptedDonorId());
    }

    @Test
    void getRequest_showsADonorOnlyTheirOwnPart() {
        request.claimCompletion(first, Instant.now(), null, Instant.now());
        request.disputeCompletion("never arrived", Instant.now());
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        BloodRequestViewDto seenBySecond = service.getRequest(request.getId(), second.getId());
        assertEquals(List.of(second.getId()),
                seenBySecond.acceptances().stream().map(BloodRequestViewDto.AcceptanceView::donorId).toList());
        assertNull(seenBySecond.acceptedDonorId());
        assertNull(seenBySecond.timeline().disputeReason());
        assertTrue(seenBySecond.chatAvailable());

        BloodRequestViewDto seenByFirst = service.getRequest(request.getId(), first.getId());
        assertEquals(first.getId(), seenByFirst.acceptedDonorId());
        assertEquals("never arrived", seenByFirst.timeline().disputeReason());

        BloodRequestViewDto seenByRequester = service.getRequest(request.getId(), request.getRequester().getId());
        assertEquals(2, seenByRequester.acceptances().size());
        assertEquals("never arrived", seenByRequester.timeline().disputeReason());
    }

    @Test
    void withdraw_responseDoesNotNameTheOtherDonors() {
        BloodRequestViewDto view = service.withdrawAcceptance(request.getId(), first.getId(), "busy")
                .getSuccess().getData();

        assertNull(view.acceptedDonorId());
        assertTrue(view.acceptances().isEmpty());
    }

    @Test
    void accept_refusesADonorWhoWithdrewInsteadOfFailingOnTheConstraint() {
        service.withdrawAcceptance(request.getId(), first.getId(), "busy");
        first.setIsVerified(true);
        when(userRepository.findByIdForUpdate(first.getId())).thenReturn(Optional.of(first));
        when(donorAcceptanceRepository.existsByRequestIdAndDonorId(request.getId(), first.getId())).thenReturn(true);

        AuthException error = assertThrows(AuthException.class,
                () -> service.acceptRequest(request.getId(), first.getId()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        assertTrue(request.needsMoreDonors());
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName("Test");
        user.setLastName("User");
        user.setBloodGroup(BloodGroup.A_POSITIVE);
        return user;
    }
}
