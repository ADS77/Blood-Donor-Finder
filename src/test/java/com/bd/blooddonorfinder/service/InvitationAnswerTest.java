package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.application.dto.AnswerQuestionRequest;
import com.bd.blooddonorfinder.modules.request.application.dto.AskQuestionRequest;
import com.bd.blooddonorfinder.modules.request.application.dto.DeclineInvitationRequest;
import com.bd.blooddonorfinder.modules.request.application.dto.InvitationDto;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.application.service.InvitationService;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorQuestion;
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
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import jakarta.validation.Validation;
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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Declining an invitation, and the questions asked before answering it. */
@ExtendWith(MockitoExtension.class)
class InvitationAnswerTest {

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

    private final User requester = user("Rina");
    private final User donor = user("Dipu");
    private final BloodRequest request = new BloodRequest();
    private final Invitation invitation = new Invitation();

    @BeforeEach
    void setUp() {
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(1);
        request.setStatus(RequestStatus.PENDING);
        invitation.setId(UUID.randomUUID());
        invitation.setRequest(request);
        invitation.setDonor(donor);
        invitation.setRequester(requester);
        invitation.setExpiresAt(Instant.now().plus(1, ChronoUnit.HOURS));
        lenient().when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
        lenient().when(questionRepository.save(any())).thenAnswer(call -> {
            DonorQuestion question = call.getArgument(0);
            question.setId(question.getId() != null ? question.getId() : UUID.randomUUID());
            return question;
        });
    }

    @ParameterizedTest
    @EnumSource(value = InvitationStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void decline_isRefusedOnceTheInvitationIsSettled(InvitationStatus status) {
        invitation.setStatus(status);

        assertThrows(InvalidOperationException.class, () -> decline(true));

        assertEquals(status, invitation.getStatus());
        verifyNoInteractions(notificationService);
    }

    @Test
    void decline_isRefusedAfterTheInvitationExpired() {
        invitation.setExpiresAt(Instant.now().minusSeconds(1));

        assertThrows(InvalidOperationException.class, () -> decline(true));
    }

    @Test
    void decline_keepsTheReasonPrivateUnlessTheDonorSharesIt() {
        decline(false);

        assertEquals(InvitationStatus.DECLINED, invitation.getStatus());
        assertNull(invitation.getDeclineReason());
        assertEquals("", payloadSentTo(requester, NotificationType.INVITATION_DECLINED).get("reason"));
    }

    @Test
    void decline_passesOnASharedReason() {
        decline(true);

        assertEquals("TOO_FAR", payloadSentTo(requester, NotificationType.INVITATION_DECLINED).get("reason"));
    }

    @Test
    void question_reachesTheRequesterWithEverythingNeededToAnswer() {
        service.askQuestion(invitation.getId(), donor.getId(), "  Which ward? ");

        Map<String, Object> payload = payloadSentTo(requester, NotificationType.DONOR_QUESTION);
        assertEquals("Which ward?", payload.get("question"));
        assertEquals(request.getId().toString(), payload.get("requestId"));
        assertEquals(invitation.getId().toString(), payload.get("invitationId"));
    }

    @Test
    void question_isRefusedWhileTheLastOneWaitsForAnAnswer() {
        stubQuestions(question(null));

        assertThrows(InvalidOperationException.class,
                () -> service.askQuestion(invitation.getId(), donor.getId(), "Another?"));

        verifyNoInteractions(notificationService);
    }

    @Test
    void question_isRefusedAfterTheInvitationExpired() {
        invitation.setExpiresAt(Instant.now().minusSeconds(1));

        assertThrows(InvalidOperationException.class,
                () -> service.askQuestion(invitation.getId(), donor.getId(), "Which ward?"));
    }

    @Test
    void answer_reachesTheDonor() {
        DonorQuestion question = question(null);
        when(questionRepository.findById(question.getId())).thenReturn(Optional.of(question));

        service.answerQuestion(question.getId(), requester.getId(), " Ward 4 ");

        Map<String, Object> payload = payloadSentTo(donor, NotificationType.QUESTION_ANSWERED);
        assertEquals("Ward 4", payload.get("answer"));
        assertEquals(invitation.getId().toString(), payload.get("invitationId"));
    }

    @Test
    void invitations_carryTheLatestQuestionForBothSides() {
        stubQuestions(question("Ward 4"), question(null));

        InvitationDto detail = service.getInvitationDetail(invitation.getId(), donor.getId());

        assertNull(detail.getLatestQuestion().getAnswer());
        when(requestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        when(invitationRepository.findByRequestIdOrderByInvitedAtDesc(request.getId()))
                .thenReturn(List.of(invitation));
        InvitationDto listed = service.getRequestInvitations(request.getId(), requester.getId()).get(0);
        assertEquals(detail.getLatestQuestion().getId(), listed.getLatestQuestion().getId());
    }

    @Test
    void incoming_leavesOutInvitationsTheDonorCannotAcceptAnymore() {
        when(invitationRepository.findByDonorIdAndStatusIn(eq(donor.getId()), any()))
                .thenReturn(List.of(invitation));
        assertEquals(1, service.getIncomingInvitations(donor.getId()).size());

        invitation.setExpiresAt(Instant.now().minusSeconds(1));
        assertTrue(service.getIncomingInvitations(donor.getId()).isEmpty());

        invitation.setExpiresAt(Instant.now().plusSeconds(60));
        request.setStatus(RequestStatus.ACCEPTED);
        assertTrue(service.getIncomingInvitations(donor.getId()).isEmpty());
    }

    @Test
    void questionAndAnswer_mustHaveTextOfAReasonableLength() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new AskQuestionRequest("Which ward?")).isEmpty());
            assertFalse(validator.validate(new AskQuestionRequest(" ")).isEmpty());
            assertFalse(validator.validate(new AskQuestionRequest("x".repeat(501))).isEmpty());
            assertFalse(validator.validate(new AnswerQuestionRequest(null)).isEmpty());
            assertFalse(validator.validate(new AnswerQuestionRequest("x".repeat(501))).isEmpty());
        }
    }

    private void decline(boolean shareReason) {
        service.declineInvitation(invitation.getId(), donor.getId(),
                new DeclineInvitationRequest("TOO_FAR", shareReason));
    }

    private Map<String, Object> payloadSentTo(User recipient, NotificationType type) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).notify(eq(recipient.getId()), eq(type), any(), payload.capture());
        return payload.getValue();
    }

    private void stubQuestions(DonorQuestion... questions) {
        when(questionRepository.findByInvitationIdInOrderByAskedAtAsc(List.of(invitation.getId())))
                .thenReturn(List.of(questions));
    }

    private DonorQuestion question(String answer) {
        DonorQuestion question = new DonorQuestion();
        question.setId(UUID.randomUUID());
        question.setInvitation(invitation);
        question.setDonor(donor);
        question.setRequester(requester);
        question.setQuestion("Which ward?");
        if (answer != null) {
            question.answerQuestion(answer);
        }
        return question;
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        user.setLastName("User");
        return user;
    }
}
