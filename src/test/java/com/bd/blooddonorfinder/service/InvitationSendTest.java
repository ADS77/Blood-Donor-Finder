package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import java.time.LocalDateTime;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import java.util.Set;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.application.dto.InvitationDto;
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
import com.bd.blooddonorfinder.modules.trust.application.dto.RateLimitStatusDto;
import com.bd.blooddonorfinder.modules.trust.application.service.RateLimitService;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitAction;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.exception.AccessNotAllowedException;
import com.bd.blooddonorfinder.shared.exception.RateLimitExceededException;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import jakarta.validation.Validation;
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
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Which donors an invitation reaches, and how it counts against the hourly limit. */
@ExtendWith(MockitoExtension.class)
class InvitationSendTest {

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

    private final User requester = donor();
    private final BloodRequest request = new BloodRequest();

    @BeforeEach
    void setUp() {
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(3);
        request.setStatus(RequestStatus.PENDING);
        lenient().when(requestRepository.findForUpdateById(request.getId())).thenReturn(Optional.of(request));
        lenient().when(requestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        lenient().when(rateLimitService.tryConsume(any(), any(), anyInt())).thenReturn(true);
        lenient().when(invitationRepository.saveAll(any())).thenAnswer(call -> {
            List<Invitation> saved = call.getArgument(0);
            saved.stream().filter(i -> i.getId() == null).forEach(i -> i.setId(UUID.randomUUID()));
            return saved;
        });
    }

    @Test
    void invite_skipsPeopleWhoCannotDonateToTheRequest() {
        User good = donor();
        User inactive = donor();
        inactive.setActive(false);
        User unverified = donor();
        unverified.setIsVerified(false);
        User unavailable = donor();
        unavailable.setIsAvailable(false);
        User alreadyDonating = donor();
        request.addAcceptance(DonorAcceptance.create(request, alreadyDonating));
        User withdrew = donor();
        DonorAcceptance withdrawn = DonorAcceptance.create(request, withdrew);
        request.addAcceptance(withdrawn);
        withdrawn.withdraw("busy");
        request.releaseDonor(withdrawn);

        User hidden = donor();
        hidden.setPrivacySettings(new PrivacySettingsDto(false, true, true).toMap());
        User busy = donor();
        when(donorCommitments.findBusyDonorIds()).thenReturn(Set.of(busy.getId()));
        User resting = donor();
        resting.setLastDonationDate(LocalDateTime.now().minusDays(30));
        User blocked = donor();
        when(blockService.findBlockedEitherWay(requester.getId())).thenReturn(Set.of(blocked.getId()));

        List<InvitationDto> sent =
                invite(good, hidden, resting, busy, blocked, inactive, unverified, unavailable, alreadyDonating, withdrew, requester);

        assertEquals(List.of(good.getId()), sent.stream().map(InvitationDto::getDonorId).toList());
        verify(rateLimitService).tryConsume(requester.getId(), RateLimitAction.SEND_INVITATION, 1);
    }

    @Test
    void invite_skipsDonorsWhoseBloodThePatientCannotReceive() {
        User aPositive = donor();
        User oNegative = donor();
        oNegative.setBloodGroup(BloodGroup.O_NEGATIVE);
        User bPositive = donor();
        bPositive.setBloodGroup(BloodGroup.B_POSITIVE);
        User unknown = donor();
        unknown.setBloodGroup(null);

        List<InvitationDto> sent = invite(aPositive, oNegative, bPositive, unknown);

        assertEquals(Set.of(aPositive.getId(), oNegative.getId()),
                sent.stream().map(InvitationDto::getDonorId).collect(java.util.stream.Collectors.toSet()));
        verify(notificationService, never()).notify(eq(bPositive.getId()), any(), any(), any());
    }

    @Test
    void invite_explainsWhyADonorWithAnotherGroupCannotBeInvited() {
        User bPositive = donor();
        bPositive.setBloodGroup(BloodGroup.B_POSITIVE);

        InvalidOperationException error = assertThrows(InvalidOperationException.class, () -> invite(bPositive));

        assertEquals("B+ blood cannot be given to a patient who needs A+.", error.getMessage());
        verifyNoInteractions(rateLimitService, notificationService, eventProducer);
    }

    @Test
    void renotify_leavesOutInvitedDonorsWhoCannotGiveToThePatient() {
        User bPositive = donor();
        bPositive.setBloodGroup(BloodGroup.B_POSITIVE);
        Invitation invitation = invitation(bPositive, InvitationStatus.PENDING);
        when(invitationRepository.findByRequestIdAndStatus(request.getId(), InvitationStatus.PENDING.name()))
                .thenReturn(List.of(invitation));
        when(rateLimitService.checkAndIncrementRateLimit(any(), any())).thenReturn(true);

        service.renotifyDonors(request.getId(), requester.getId());

        verify(notificationService, never()).notify(eq(bPositive.getId()), any(), any(), any());
    }

    @Test
    void invite_showsAHiddenNameOnlyAfterTheDonorAccepts() {
        User donor = donor();
        donor.setFirstName("Rahim");
        donor.setPrivacySettings(new PrivacySettingsDto(true, false, true).toMap());
        Invitation invitation = new Invitation();
        invitation.setId(UUID.randomUUID());
        invitation.setRequest(request);
        invitation.setDonor(donor);
        invitation.setRequester(requester);
        when(invitationRepository.findByRequestIdOrderByInvitedAtDesc(request.getId())).thenReturn(List.of(invitation));

        assertEquals(donor.publicName(), donorNameSeenByRequester());

        invitation.accept();

        assertEquals(donor.fullName(), donorNameSeenByRequester());
    }

    private String donorNameSeenByRequester() {
        return service.getRequestInvitations(request.getId(), requester.getId()).get(0).getDonorName();
    }

    @Test
    void invite_countsEveryDonorAgainstTheHourlyLimit() {
        invite(donor(), donor(), donor());

        verify(rateLimitService).tryConsume(requester.getId(), RateLimitAction.SEND_INVITATION, 3);
    }

    @Test
    void invite_sendsNothingOverTheLimit_evenWithoutAnOpenWindow() {
        when(rateLimitService.tryConsume(any(), any(), anyInt())).thenReturn(false);
        when(rateLimitService.getRateLimitStatus(any(), any()))
                .thenReturn(RateLimitStatusDto.builder().remainingCount(1).windowEnd(null).build());

        assertThrows(RateLimitExceededException.class, () -> invite(donor(), donor()));

        verifyNoInteractions(notificationService, eventProducer);
    }

    @Test
    void invite_usesNoneOfTheLimitWhenNobodyIsLeftToInvite() {
        assertTrue(invite(requester).isEmpty());

        verifyNoInteractions(rateLimitService, notificationService, eventProducer);
    }

    @ParameterizedTest
    @EnumSource(value = InvitationStatus.class, names = {"WITHDRAWN", "EXPIRED"})
    void invite_reopensAnInvitationTheDonorNeverAnswered(InvitationStatus status) {
        User donor = donor();
        Invitation old = invitation(donor, status);
        old.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));

        List<InvitationDto> sent = invite(donor);

        assertEquals(old.getId(), sent.get(0).getId());
        assertEquals(InvitationStatus.PENDING, old.getStatus());
        assertFalse(old.isExpired());
        assertNull(old.getRespondedAt());
    }

    @ParameterizedTest
    @EnumSource(value = InvitationStatus.class, names = {"PENDING", "ACCEPTED", "DECLINED"})
    void invite_leavesAnsweredAndOpenInvitationsAlone(InvitationStatus status) {
        User donor = donor();
        Invitation old = invitation(donor, status);

        assertTrue(invite(donor).isEmpty());
        assertEquals(status, old.getStatus());
    }

    @Test
    void invite_acceptsAtMostTenDonorsPerCall() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(body(ids(10))).isEmpty());
            assertFalse(validator.validate(body(ids(11))).isEmpty());
        }
    }

    @Test
    void renotify_remindsDonorsWhoHaveNotAnswered() {
        Invitation pending = invitation(donor(), InvitationStatus.PENDING);
        when(rateLimitService.checkAndIncrementRateLimit(requester.getId(), RateLimitAction.RENOTIFY_DONORS))
                .thenReturn(true);
        when(invitationRepository.findByRequestIdAndStatus(request.getId(), "PENDING"))
                .thenReturn(List.of(pending));

        service.renotifyDonors(request.getId(), requester.getId());

        verify(notificationService).notify(eq(pending.getDonor().getId()),
                eq(NotificationType.INVITATION_RECEIVED), eq(pending.getId()), any());
    }

    @Test
    void renotify_checksOwnershipBeforeUsingTheLimit() {
        assertThrows(AccessNotAllowedException.class,
                () -> service.renotifyDonors(request.getId(), UUID.randomUUID()));

        verifyNoInteractions(rateLimitService);
    }

    private List<InvitationDto> invite(User... donors) {
        lenient().when(userRepository.findAllById(any())).thenReturn(Arrays.asList(donors));
        return service.sendInvitations(request.getId(), requester.getId(),
                body(Arrays.stream(donors).map(User::getId).toList()));
    }

    private Invitation invitation(User donor, InvitationStatus status) {
        Invitation invitation = new Invitation();
        invitation.setId(UUID.randomUUID());
        invitation.setRequest(request);
        invitation.setDonor(donor);
        invitation.setRequester(requester);
        invitation.setStatus(status);
        invitation.setExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));
        lenient().when(invitationRepository.findByRequestIdOrderByInvitedAtDesc(request.getId()))
                .thenReturn(List.of(invitation));
        return invitation;
    }

    private static List<UUID> ids(int count) {
        return Stream.generate(UUID::randomUUID).limit(count).toList();
    }

    private static SendInvitationRequest body(List<UUID> donorIds) {
        return new SendInvitationRequest(donorIds, null);
    }

    private static User donor() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName("Test");
        user.setLastName("User");
        user.setActive(true);
        user.setIsVerified(true);
        user.setIsAvailable(true);
        user.setBloodGroup(BloodGroup.A_POSITIVE);
        return user;
    }
}
