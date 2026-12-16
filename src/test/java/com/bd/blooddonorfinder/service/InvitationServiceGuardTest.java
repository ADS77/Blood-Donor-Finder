package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.request.application.dto.ScheduleDto;
import com.bd.blooddonorfinder.modules.request.application.dto.SendInvitationRequest;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.application.service.InvitationService;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.model.InvitationStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorQuestionRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.trust.application.service.RateLimitService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.exception.AccessNotAllowedException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Who may invite donors and book appointments, and for which requests. */
@ExtendWith(MockitoExtension.class)
class InvitationServiceGuardTest {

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

    private final User requester = user();
    private final User donor = user();
    private final BloodRequest request = new BloodRequest();
    private DonorAcceptance acceptance;

    @BeforeEach
    void setUp() {
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(1);
        request.setStatus(RequestStatus.ACCEPTED);
        acceptance = DonorAcceptance.create(request, donor);
        request.addAcceptance(acceptance);
        lenient().when(requestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        lenient().when(requestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        lenient().when(rateLimitService.checkAndIncrementRateLimit(any(), any())).thenReturn(true);
        lenient().when(userRepository.findById(donor.getId())).thenReturn(Optional.of(donor));
        lenient().when(scheduleRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void invite_isRefusedForSomeoneElsesRequest() {
        request.setStatus(RequestStatus.PENDING);

        assertThrows(AccessNotAllowedException.class,
                () -> service.sendInvitations(request.getId(), UUID.randomUUID(), new SendInvitationRequest()));

        verifyNoInteractions(invitationRepository, notificationService, rateLimitService);
    }

    @ParameterizedTest
    @EnumSource(value = RequestStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void invite_isRefusedOnceTheRequestNoLongerNeedsDonors(RequestStatus status) {
        request.setStatus(status);

        assertThrows(InvalidOperationException.class,
                () -> service.sendInvitations(request.getId(), requester.getId(), new SendInvitationRequest()));

        verifyNoInteractions(invitationRepository, notificationService);
    }

    @Test
    void invite_worksWhileOneDonationIsReviewedAndUnitsAreStillOpen() {
        request.setStatus(RequestStatus.PENDING_APPROVAL);
        request.setRequiredQuantity(3);
        SendInvitationRequest body = new SendInvitationRequest();
        body.setDonorIds(List.of());

        assertEquals(0, service.sendInvitations(request.getId(), requester.getId(), body).size());
    }

    @ParameterizedTest
    @EnumSource(value = RequestStatus.class, names = {"CANCELLED", "EXPIRED", "FULFILLED"})
    void schedule_isRefusedForARequestThatIsOver(RequestStatus status) {
        request.setStatus(status);

        assertThrows(InvalidOperationException.class,
                () -> service.scheduleRequest(request.getId(), donor.getId(), schedule(null)));

        verifyNoInteractions(scheduleRepository, notificationService);
    }

    @Test
    void schedule_isRefusedForADonorWhoWithdrewOrNeverAccepted() {
        acceptance.withdraw("busy");

        assertThrows(InvalidOperationException.class,
                () -> service.scheduleRequest(request.getId(), requester.getId(), schedule(donor.getId())));
        assertThrows(InvalidOperationException.class,
                () -> service.scheduleRequest(request.getId(), requester.getId(), schedule(UUID.randomUUID())));

        verifyNoInteractions(scheduleRepository, notificationService);
    }

    @Test
    void schedule_worksForBothSidesWhileTheDonorIsWaitingToDonate() {
        assertEquals("Hospital",
                service.scheduleRequest(request.getId(), donor.getId(), schedule(null)).getLocationName());
        assertEquals("Hospital",
                service.scheduleRequest(request.getId(), requester.getId(), schedule(donor.getId())).getLocationName());
    }

    @Test
    void invitationDetail_namesTheHospital() {
        request.setHospitalName("Square Hospital");
        Invitation invitation = new Invitation();
        invitation.setId(UUID.randomUUID());
        invitation.setRequest(request);
        invitation.setDonor(donor);
        invitation.setRequester(requester);
        invitation.setStatus(InvitationStatus.PENDING);
        when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));

        assertEquals("Square Hospital",
                service.getInvitationDetail(invitation.getId(), donor.getId()).getHospitalName());
    }

    private static ScheduleDto schedule(UUID donorId) {
        return ScheduleDto.builder().donorId(donorId).scheduledTime(Instant.now()).locationName("Hospital").build();
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName("Test");
        user.setLastName("User");
        return user;
    }
}
