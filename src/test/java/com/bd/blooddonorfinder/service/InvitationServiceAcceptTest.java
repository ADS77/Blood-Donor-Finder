package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.application.service.InvitationService;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.model.InvitationStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorQuestionRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.trust.application.service.RateLimitService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AccessNotAllowedException;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Accepting an invitation must register the donor on the blood request, through
 * the same use case as a direct accept. Otherwise chat, scheduling, withdrawal
 * and completion all reject the donor afterwards.
 */
@ExtendWith(MockitoExtension.class)
class InvitationServiceAcceptTest {

    @Mock
    private InvitationRepository invitationRepository;
    @Mock
    private BloodRequestRepository requestRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private DonorQuestionRepository questionRepository;
    @Mock
    private RequestScheduleRepository scheduleRepository;
    @Mock
    private GenericKafkaEventProducer eventProducer;
    @Mock
    private RateLimitService rateLimitService;
    @Mock
    private BloodRequestSearchRepository bloodRequestSearchRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BloodRequestService bloodRequestService;

    @Mock
    private BlockService blockService;
    @Mock
    private DonorCommitments donorCommitments;
    @Spy
    private DonationGap donationGap = new DonationGap(90);
    @InjectMocks
    private InvitationService service;

    private Invitation invitation;
    private UUID donorId;
    private UUID requestId;

    @BeforeEach
    void setUp() {
        User donor = user("Donor");
        User requester = user("Requester");
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);

        invitation = new Invitation();
        invitation.setId(UUID.randomUUID());
        invitation.setRequest(request);
        invitation.setDonor(donor);
        invitation.setRequester(requester);
        invitation.setExpiresAt(Instant.now().plus(1, ChronoUnit.HOURS));

        donorId = donor.getId();
        requestId = request.getId();
        when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
    }

    @Test
    void accept_registersDonorOnTheBloodRequest() {
        service.acceptInvitation(invitation.getId(), donorId);

        verify(bloodRequestService).acceptRequest(requestId, donorId);
        assertEquals(InvitationStatus.ACCEPTED, invitation.getStatus());
        verify(invitationRepository).save(invitation);
        verify(eventProducer).publishEvent(any());
    }

    @Test
    void accept_leavesInvitationPendingWhenTheRequestRejectsTheDonor() {
        when(bloodRequestService.acceptRequest(requestId, donorId))
                .thenThrow(new AuthException(ErrorCode.REQUEST_ALREADY_ACCEPTED, "full"));

        assertThrows(AuthException.class, () -> service.acceptInvitation(invitation.getId(), donorId));

        assertEquals(InvitationStatus.PENDING, invitation.getStatus());
        verify(invitationRepository, never()).save(any());
        verifyNoInteractions(eventProducer);
    }

    @Test
    void accept_rejectsSomeoneElsesInvitation() {
        assertThrows(AccessNotAllowedException.class,
                () -> service.acceptInvitation(invitation.getId(), UUID.randomUUID()));

        verifyNoInteractions(bloodRequestService);
    }

    @Test
    void accept_rejectsInvitationThatIsNoLongerPending() {
        invitation.withdraw();

        assertThrows(InvalidOperationException.class,
                () -> service.acceptInvitation(invitation.getId(), donorId));

        verifyNoInteractions(bloodRequestService);
        assertEquals(InvitationStatus.WITHDRAWN, invitation.getStatus());
    }

    @Test
    void accept_rejectsExpiredInvitationTheWorkerHasNotSweptYet() {
        invitation.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));

        assertThrows(InvalidOperationException.class,
                () -> service.acceptInvitation(invitation.getId(), donorId));

        verifyNoInteractions(bloodRequestService);
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        user.setLastName("User");
        user.setIsVerified(true);
        return user;
    }
}
