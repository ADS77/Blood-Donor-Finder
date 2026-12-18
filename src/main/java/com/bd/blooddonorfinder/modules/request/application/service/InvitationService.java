package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.request.application.dto.*;
import com.bd.blooddonorfinder.modules.request.domain.model.*;
import com.bd.blooddonorfinder.modules.request.domain.model.es.BloodRequestSearchDocument;
import com.bd.blooddonorfinder.modules.request.domain.repository.*;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.trust.application.dto.RateLimitStatusDto;
import com.bd.blooddonorfinder.modules.trust.application.service.RateLimitService;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitAction;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.RateLimitExceededException;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.model.events.*;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.shared.exception.AccessNotAllowedException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class InvitationService {

    private static final Duration INVITATION_LIFETIME = Duration.ofHours(48);

    private final InvitationRepository invitationRepository;
    private final BloodRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final DonorQuestionRepository questionRepository;
    private final RequestScheduleRepository scheduleRepository;
    private final GenericKafkaEventProducer eventProducer;
    private final RateLimitService rateLimitService;
    private final BloodRequestSearchRepository bloodRequestSearchRepository;
    private final NotificationService notificationService;
    private final BloodRequestService bloodRequestService;
    private final BlockService blockService;
    private final DonationGap donationGap;
    private final DonorCommitments donorCommitments;

    @Value("${default.geo.search.radius:30}")
    private double defaultSearchRadiusKm;

    @Transactional
    public List<InvitationDto> sendInvitations(UUID requestId, UUID requesterId, SendInvitationRequest request) {
        // Locked, or a cancel in between would leave new invitations for a closed request
        BloodRequest bloodRequest = requestRepository.findForUpdateById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("BloodRequest", requestId));
        if (!bloodRequest.getRequester().getId().equals(requesterId)) {
            throw new AccessNotAllowedException("You can only invite donors to your own requests");
        }
        if (!bloodRequest.isAcceptingDonors()) {
            throw new InvalidOperationException("This request is no longer looking for donors");
        }

        List<User> donors = findInvitableDonors(bloodRequest, request.getDonorIds());
        Map<UUID, Invitation> previous = invitationRepository.findByRequestIdOrderByInvitedAtDesc(requestId).stream()
                .collect(Collectors.toMap(invitation -> invitation.getDonor().getId(), Function.identity()));
        List<User> newDonors = donors.stream()
                .filter(donor -> !previous.containsKey(donor.getId()) || previous.get(donor.getId()).isReopenable())
                .toList();
        if (newDonors.isEmpty()) {
            log.info("No new donors to invite for request {}", requestId);
            return List.of();
        }
        consumeInvitationLimit(requesterId, newDonors.size());

        Instant expiresAt = Instant.now().plus(INVITATION_LIFETIME);
        List<Invitation> invitations = invitationRepository.saveAll(newDonors.stream()
                .map(donor -> prepareInvitation(bloodRequest, donor, previous.get(donor.getId()),
                        request.getMessage(), expiresAt))
                .toList());
        log.info("Sent {} invitations for request {}", invitations.size(), requestId);

        invitations.forEach(this::notifyInvited);
        publishInvitationsSent(bloodRequest, invitations, request.getMessage(), expiresAt);
        return toDtos(invitations);
    }

    /** Leaves out people who could not accept: the requester, donors whose blood the patient cannot receive, resting or busy donors, hidden, blocked or inactive accounts and earlier donors. */
    private List<User> findInvitableDonors(BloodRequest request, List<UUID> donorIds) {
        Set<UUID> excluded = request.getAcceptances().stream()
                .map(acceptance -> acceptance.getDonor().getId())
                .collect(Collectors.toSet());
        Set<UUID> blocked = blockService.findBlockedEitherWay(request.getRequester().getId());
        Set<UUID> busy = donorCommitments.findBusyDonorIds();
        List<User> others = userRepository.findAllById(Set.copyOf(donorIds)).stream()
                .filter(donor -> !donor.getId().equals(request.getRequester().getId()))
                .toList();
        List<User> compatible = others.stream()
                .filter(donor -> donor.canDonateTo(request.getBloodGroup()))
                .toList();
        if (compatible.isEmpty() && !others.isEmpty()) {
            throw new InvalidOperationException(cannotGiveMessage(others, request.getBloodGroup()));
        }
        return compatible.stream()
                .filter(donor -> !blocked.contains(donor.getId()))
                .filter(donor -> !excluded.contains(donor.getId()) && !request.hasDonor(donor.getId()))
                .filter(User::canBeFound)
                .filter(donationGap::hasPassedFor)
                .filter(donor -> !busy.contains(donor.getId()))
                .filter(donor -> donor.isActive() && Boolean.TRUE.equals(donor.getIsVerified()))
                .filter(donor -> !Boolean.FALSE.equals(donor.getIsAvailable()))
                .toList();
    }

    private static String cannotGiveMessage(List<User> donors, BloodGroup needed) {
        if (donors.size() == 1 && donors.get(0).getBloodGroup() == null) {
            return "This donor has not added their blood group yet, so they cannot be invited.";
        }
        if (donors.size() == 1) {
            return donors.get(0).getBloodGroup().getDisplayName()
                    + " blood cannot be given to a patient who needs " + needed.getDisplayName() + ".";
        }
        return "None of these donors can give blood to a patient who needs " + needed.getDisplayName() + ".";
    }

    private void consumeInvitationLimit(UUID requesterId, int count) {
        if (rateLimitService.tryConsume(requesterId, RateLimitAction.SEND_INVITATION, count)) {
            return;
        }
        RateLimitStatusDto status = rateLimitService.getRateLimitStatus(requesterId, RateLimitAction.SEND_INVITATION);
        long retryAfterSeconds = secondsUntil(status.getWindowEnd());
        throw new RateLimitExceededException(
                "Invitation limit exceeded. " + status.getRemainingCount() +
                        " remaining. Try again in " + formatDuration(retryAfterSeconds) + ".",
                retryAfterSeconds);
    }

    private static Invitation prepareInvitation(BloodRequest request, User donor, Invitation previous,
                                                String message, Instant expiresAt) {
        // One row per donor and request, so inviting again reopens it
        if (previous != null) {
            previous.reopen(message, expiresAt);
            return previous;
        }
        Invitation invitation = new Invitation();
        invitation.setRequest(request);
        invitation.setDonor(donor);
        invitation.setRequester(request.getRequester());
        invitation.setMessage(message);
        invitation.setExpiresAt(expiresAt);
        return invitation;
    }

    private void notifyInvited(Invitation invitation) {
        BloodRequest request = invitation.getRequest();
        notifyQuietly(invitation.getDonor().getId(), NotificationType.INVITATION_RECEIVED, invitation.getId(),
                Map.of(
                        "invitationId", invitation.getId().toString(),
                        "requestId", request.getId().toString(),
                        "requesterName", invitation.getRequester().fullName(),
                        "bloodGroup", request.getBloodGroup().name(),
                        "urgency", request.getUrgency() != null ? request.getUrgency().name() : "ROUTINE",
                        "message", invitation.getMessage() != null ? invitation.getMessage() : "",
                        "expiresAt", invitation.getExpiresAt() != null ? invitation.getExpiresAt().toString() : ""
                ));
    }

    private void publishInvitationsSent(BloodRequest request, List<Invitation> invitations,
                                        String message, Instant expiresAt) {
        try {
            eventProducer.publishEvent(InvitationSentEvent.of(
                    request.getId(),
                    request.getRequester().getId(),
                    request.getRequester().fullName(),
                    invitations.stream().map(invitation -> invitation.getDonor().getId()).toList(),
                    request.getBloodGroup().toString(),
                    message,
                    expiresAt));
        } catch (Exception e) {
            log.error("Failed to publish InvitationSentEvent for requestId: {}", request.getId(), e);
        }
    }

    /** The change itself matters more than its notification, so a failure is only logged. */
    private void notifyQuietly(UUID recipientId, NotificationType type, UUID referenceId,
                               Map<String, Object> payload) {
        try {
            notificationService.notify(recipientId, type, referenceId, payload);
        } catch (Exception e) {
            log.warn("Failed to send {} notification to {}: {}", type, recipientId, e.getMessage());
        }
    }

    /**
     * Donor accepts an invitation. This claims the underlying blood request
     * through {@link BloodRequestService#acceptRequest}, so the donor is
     * registered and the requester notified exactly as for a direct accept.
     * If the request rejects the donor, the whole transaction rolls back and
     * the invitation stays PENDING.
     */
    @Transactional
    public void acceptInvitation(UUID invitationId, UUID donorId) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new AccessNotAllowedException("You can only accept your own invitations");
        }
        requireOpen(invitation);

        bloodRequestService.acceptRequest(invitation.getRequest().getId(), donorId);

        invitation.accept();
        invitationRepository.save(invitation);
        log.info("Invitation {} accepted by donor {}", invitationId, donorId);

        // Publish InvitationAcceptedEvent
        try {
            InvitationAcceptedEvent event = InvitationAcceptedEvent.of(
                    invitationId,
                    invitation.getRequest().getId(),
                    donorId,
                    invitation.getDonor().fullName(),
                    invitation.getRequester().getId()
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish InvitationAcceptedEvent for invitationId: {}", invitationId, e);
        }
    }

    @Transactional
    public void declineInvitation(UUID invitationId, UUID donorId, DeclineInvitationRequest request) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new AccessNotAllowedException("You can only decline your own invitations");
        }

        requireOpen(invitation);

        String sharedReason = request.isShareReason() ? request.getReason() : null;
        invitation.decline(sharedReason);
        invitationRepository.save(invitation);
        log.info("Invitation {} declined by donor {}", invitationId, donorId);

        String donorName = invitation.getDonor().publicName();
        notifyQuietly(invitation.getRequester().getId(), NotificationType.INVITATION_DECLINED,
                invitation.getRequest().getId(),
                Map.of(
                        "invitationId", invitationId.toString(),
                        "requestId", invitation.getRequest().getId().toString(),
                        "donorId", donorId.toString(),
                        "donorName", donorName,
                        "reason", sharedReason != null ? sharedReason : ""
                ));

        // Publish InvitationDeclinedEvent for event-driven consumers
        try {
            InvitationDeclinedEvent event = InvitationDeclinedEvent.of(
                    invitationId,
                    invitation.getRequest().getId(),
                    donorId,
                    donorName,
                    invitation.getRequester().getId(),
                    sharedReason
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish InvitationDeclinedEvent for invitationId: {}", invitationId, e);
        }
    }

    @Transactional(readOnly = true)
    public List<InvitationDto> getIncomingInvitations(UUID donorId) {
        List<String> statuses = List.of(InvitationStatus.PENDING.name());
        Set<UUID> blocked = blockService.findBlockedEitherWay(donorId);
        // A request with enough donors may need one again, so its invitations stay open but hidden
        return toDtos(invitationRepository.findByDonorIdAndStatusIn(donorId, statuses).stream()
                .filter(invitation -> !invitation.isExpired() && invitation.getRequest().isAcceptingDonors())
                .filter(invitation -> !blocked.contains(invitation.getRequester().getId()))
                .toList());
    }

    private void requireNotBlocked(User donor, User requester) {
        if (blockService.isBlockedBetween(donor.getId(), requester.getId())) {
            throw new AccessNotAllowedException("You can't message this person");
        }
    }

    private static void requireOpen(Invitation invitation) {
        if (!invitation.isPending()) {
            throw new InvalidOperationException("This invitation is no longer open");
        }
        if (invitation.isExpired()) {
            throw new InvalidOperationException("This invitation has expired");
        }
    }

    @Transactional(readOnly = true)
    public List<InvitationDto> getRequestInvitations(UUID requestId, UUID requesterId) {
        BloodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("BloodRequest", requestId));

        if (!request.getRequester().getId().equals(requesterId)) {
            throw new AccessNotAllowedException("You can only view invitations for your own requests");
        }

        return toDtos(invitationRepository.findByRequestIdOrderByInvitedAtDesc(requestId));
    }

    @Transactional
    public void withdrawInvitation(UUID requestId, UUID donorId, UUID requesterId) {
        BloodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("BloodRequest", requestId));

        if (!request.getRequester().getId().equals(requesterId)) {
            throw new AccessNotAllowedException("You can only withdraw invitations for your own requests");
        }

        Invitation invitation = invitationRepository.findByRequestIdAndDonorIdAndStatus(
                        requestId, donorId, InvitationStatus.PENDING.name())
                .orElseThrow(() -> new ResourceNotFoundException("Pending invitation not found for donor: " + donorId));

        invitation.withdraw();
        invitationRepository.save(invitation);
        log.info("Invitation withdrawn for request {} and donor {}", requestId, donorId);
    }

    @Transactional(readOnly = true)
    public InvitationDto getInvitationDetail(UUID invitationId, UUID userId) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));

        // Check access - either donor or requester
        if (!invitation.getDonor().getId().equals(userId) &&
                !invitation.getRequester().getId().equals(userId)) {
            throw new AccessNotAllowedException("You can only view your own invitations");
        }

        return toDtos(List.of(invitation)).get(0);
    }

    @Transactional
    public DonorQuestionDto askQuestion(UUID invitationId, UUID donorId, String questionText) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new AccessNotAllowedException("You can only ask questions on your own invitations");
        }

        requireOpen(invitation);
        requireNotBlocked(invitation.getDonor(), invitation.getRequester());
        DonorQuestion previous = findLatestQuestions(List.of(invitation)).get(invitationId);
        if (previous != null && !previous.isAnswered()) {
            throw new InvalidOperationException("Please wait for an answer to your last question");
        }

        DonorQuestion question = new DonorQuestion();
        question.setInvitation(invitation);
        question.setDonor(invitation.getDonor());
        question.setRequester(invitation.getRequester());
        question.setQuestion(questionText.trim());

        question = questionRepository.save(question);
        log.info("Question asked for invitation {} by donor {}", invitationId, donorId);

        UUID requestId = invitation.getRequest().getId();
        notifyQuietly(invitation.getRequester().getId(), NotificationType.DONOR_QUESTION, requestId,
                Map.of(
                        "invitationId", invitationId.toString(),
                        "requestId", requestId.toString(),
                        "donorId", donorId.toString(),
                        "donorName", invitation.getDonor().publicName(),
                        "question", question.getQuestion()
                ));
        return toQuestionDto(question);
    }

    @Transactional
    public DonorQuestionDto answerQuestion(UUID questionId, UUID requesterId, String answerText) {
        DonorQuestion question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("DonorQuestion", questionId));

        if (!question.getRequester().getId().equals(requesterId)) {
            throw new AccessNotAllowedException("You can only answer questions on your own requests");
        }

        if (question.isAnswered()) {
            throw new InvalidOperationException("Question already answered");
        }
        requireNotBlocked(question.getDonor(), question.getRequester());

        question.answerQuestion(answerText.trim());
        question = questionRepository.save(question);
        log.info("Question {} answered by requester {}", questionId, requesterId);

        Invitation invitation = question.getInvitation();
        notifyQuietly(question.getDonor().getId(), NotificationType.QUESTION_ANSWERED, invitation.getId(),
                Map.of(
                        "invitationId", invitation.getId().toString(),
                        "requestId", invitation.getRequest().getId().toString(),
                        "requesterName", question.getRequester().fullName(),
                        "answer", question.getAnswer()
                ));
        return toQuestionDto(question);
    }

    /**
     * Schedule a donation time for a blood request.
     *
     * Either the requester or the donor can schedule:
     * - Donor schedules their own availability (most common)
     * - Requester schedules on behalf of a specific donor
     *
     * @param requestId Request ID
     * @param callerId  The authenticated user (donor or requester)
     * @param scheduleDto Schedule details including donorId when requester is scheduling
     */
    @Transactional
    public ScheduleDto scheduleRequest(UUID requestId, UUID callerId, ScheduleDto scheduleDto) {
        // Locked, or a withdrawal in between would leave an appointment behind
        BloodRequest request = requestRepository.findForUpdateById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("BloodRequest", requestId));

        boolean isRequester = request.getRequester().getId().equals(callerId);
        boolean isDonor = !isRequester && isWaitingToDonate(request, callerId);
        if (!isRequester && !isDonor) {
            throw new AccessNotAllowedException("Only the requester or an accepted donor can schedule");
        }
        if (request.getStatus().isTerminal()) {
            throw new InvalidOperationException("This request is closed, so a donation can't be scheduled");
        }

        // Donors schedule their own donation; the requester names one, or gets the current donor
        UUID targetDonorId = callerId;
        if (isRequester) {
            if (scheduleDto.getDonorId() == null && request.getAcceptedDonor() == null) {
                throw new InvalidOperationException("Request must have an accepted donor to schedule, or specify donorId");
            }
            targetDonorId = scheduleDto.getDonorId() != null
                    ? scheduleDto.getDonorId() : request.getAcceptedDonor().getId();
            if (!isWaitingToDonate(request, targetDonorId)) {
                throw new InvalidOperationException("This donor is not waiting to donate to the request");
            }
        }
        UUID donorId = targetDonorId;
        User donorUser = userRepository.findById(donorId)
                .orElseThrow(() -> new ResourceNotFoundException("Donor", donorId));

        RequestSchedule schedule = scheduleRepository.findByRequestIdAndDonorId(requestId, targetDonorId)
                .orElse(new RequestSchedule());

        schedule.setRequest(request);
        schedule.setDonor(donorUser);
        schedule.setRequester(request.getRequester());
        schedule.scheduleFor(scheduleDto.getScheduledTime());
        schedule.setLocationName(scheduleDto.getLocationName());
        schedule.setLocationAddress(scheduleDto.getLocationAddress());
        schedule.setLocationLatitude(scheduleDto.getLocationLatitude());
        schedule.setLocationLongitude(scheduleDto.getLocationLongitude());
        schedule.setNotes(scheduleDto.getNotes());

        schedule = scheduleRepository.save(schedule);
        log.info("Schedule created/updated for request {} by {} (donor: {})",
                requestId, isDonor ? "donor" : "requester", targetDonorId);

        // Determine who to notify (the other party)
        UUID recipientId = isDonor ? request.getRequester().getId() : targetDonorId;
        String schedulerName = isDonor
                ? donorUser.fullName()
                : request.getRequester().fullName();
        String otherPartyName = isDonor
                ? request.getRequester().fullName()
                : donorUser.fullName();

        // Send DONATION_SCHEDULED notification to the other party
        try {
            notificationService.notify(
                    recipientId,
                    NotificationType.DONATION_SCHEDULED,
                    requestId,
                    Map.of(
                            "requestId", requestId.toString(),
                            "scheduledTime", schedule.getScheduledTime() != null
                                    ? schedule.getScheduledTime().toString() : "",
                            "locationName", schedule.getLocationName() != null
                                    ? schedule.getLocationName() : "",
                            "locationAddress", schedule.getLocationAddress() != null
                                    ? schedule.getLocationAddress() : "",
                            "schedulerName", schedulerName,
                            "otherPartyName", otherPartyName,
                            "scheduledByDonor", isDonor,
                            "bloodGroup", request.getBloodGroup().name()
                    )
            );
        } catch (Exception e) {
            log.warn("Failed to send DONATION_SCHEDULED notification to {}: {}",
                    recipientId, e.getMessage());
        }

        // Publish event for event-driven consumers
        try {
            RequestScheduledEvent event = RequestScheduledEvent.of(
                    requestId,
                    targetDonorId,
                    request.getRequester().getId(),
                    schedule.getScheduledTime(),
                    isDonor // scheduledByDonor flag
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish RequestScheduledEvent for request {}", requestId, e);
        }

        return toScheduleDto(schedule);
    }

    @Transactional
    public void renotifyDonors(UUID requestId, UUID requesterId) {
        BloodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("BloodRequest", requestId));

        if (!request.getRequester().getId().equals(requesterId)) {
            throw new AccessNotAllowedException("You can only renotify donors for your own requests");
        }

        if (!request.isAcceptingDonors()) {
            throw new InvalidOperationException("This request is no longer looking for donors");
        }

        // Rate limit: 1 renotification per 30 minutes
        if (!rateLimitService.checkAndIncrementRateLimit(requesterId, RateLimitAction.RENOTIFY_DONORS)) {
            RateLimitStatusDto status = rateLimitService.getRateLimitStatus(requesterId, RateLimitAction.RENOTIFY_DONORS);
            long retryAfterSeconds = secondsUntil(status.getWindowEnd());
            throw new RateLimitExceededException(
                    "Renotification too soon. Try again in " + formatDuration(retryAfterSeconds) + ".",
                    retryAfterSeconds);
        }

        Set<UUID> blocked = blockService.findBlockedEitherWay(requesterId);
        List<Invitation> waiting = invitationRepository
                .findByRequestIdAndStatus(requestId, InvitationStatus.PENDING.name()).stream()
                .filter(invitation -> !invitation.isExpired())
                .filter(invitation -> !blocked.contains(invitation.getDonor().getId()))
                .filter(invitation -> invitation.getDonor().canDonateTo(request.getBloodGroup()))
                .toList();
        waiting.forEach(this::notifyInvited);
        log.info("Reminded {} donors of request {}", waiting.size(), requestId);
    }

    @Transactional(readOnly = true)
    public List<BloodRequestSearchDocument> getNearbyRequests(UUID donorId, Double latitude, Double longitude, Double radiusKm) {
        User donor = userRepository.findById(donorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", donorId));

        Double effectiveLat = latitude;
        Double effectiveLon = longitude;

        // If no coordinates provided, use donor's registered location
        if (effectiveLat == null || effectiveLon == null) {
            if (donor.getGeoLocation() != null
                    && donor.getGeoLocation().getLatitude() != null
                    && donor.getGeoLocation().getLongitude() != null) {
                effectiveLat = donor.getGeoLocation().getLatitude().doubleValue();
                effectiveLon = donor.getGeoLocation().getLongitude().doubleValue();
            } else {
                log.warn("No location available for donor {} — cannot perform nearby search", donorId);
                return List.of();
            }
        }

        // Without a blood group nobody can tell which patients this donor could help
        if (donor.getBloodGroup() == null) {
            return List.of();
        }
        double effectiveRadius = radiusKm != null && radiusKm > 0 ? radiusKm : defaultSearchRadiusKm;

        // Log at debug level only - coordinates are PII
        log.debug("Searching nearby requests for donor {}: radius={}km bloodGroup={}",
                donorId, effectiveRadius, donor.getBloodGroup());

        Set<String> blocked = blockService.findBlockedEitherWay(donorId).stream()
                .map(UUID::toString)
                .collect(Collectors.toSet());
        return bloodRequestSearchRepository.findNearbyPending(
                        effectiveLat,
                        effectiveLon,
                        effectiveRadius,
                        donor.getBloodGroup(),
                        20)
                .stream()
                .filter(request -> request.getRequesterId() == null || !blocked.contains(request.getRequesterId()))
                .toList();
    }

    private static boolean isWaitingToDonate(BloodRequest request, UUID donorId) {
        return request.getDonorsAwaitingDonation().stream().anyMatch(donor -> donor.getId().equals(donorId));
    }

    private ScheduleDto toScheduleDto(RequestSchedule schedule) {
        return ScheduleDto.builder()
                .id(schedule.getId())
                .scheduledTime(schedule.getScheduledTime())
                .locationName(schedule.getLocationName())
                .locationAddress(schedule.getLocationAddress())
                .locationLatitude(schedule.getLocationLatitude())
                .locationLongitude(schedule.getLocationLongitude())
                .notes(schedule.getNotes())
                .isConfirmed(schedule.getIsConfirmed())
                .build();
    }

    private DonorQuestionDto toQuestionDto(DonorQuestion question) {
        return DonorQuestionDto.builder()
                .id(question.getId())
                .invitationId(question.getInvitation().getId())
                .question(question.getQuestion())
                .answer(question.getAnswer())
                .askedAt(question.getAskedAt())
                .answeredAt(question.getAnsweredAt())
                .isAnswered(question.isAnswered())
                .build();
    }

    private List<InvitationDto> toDtos(List<Invitation> invitations) {
        Map<UUID, DonorQuestion> questions = findLatestQuestions(invitations);
        return invitations.stream()
                .map(invitation -> toDto(invitation, questions.get(invitation.getId())))
                .toList();
    }

    private Map<UUID, DonorQuestion> findLatestQuestions(List<Invitation> invitations) {
        if (invitations.isEmpty()) {
            return Map.of();
        }
        List<UUID> invitationIds = invitations.stream().map(Invitation::getId).toList();
        return questionRepository.findByInvitationIdInOrderByAskedAtAsc(invitationIds).stream()
                .collect(Collectors.toMap(question -> question.getInvitation().getId(),
                        Function.identity(), (older, newer) -> newer));
    }

    /** Accepting a request is what introduces the donor by name. */
    private static String donorNameFor(Invitation invitation) {
        User donor = invitation.getDonor();
        return invitation.getStatus() == InvitationStatus.ACCEPTED ? donor.fullName() : donor.publicName();
    }

    private static long secondsUntil(Instant windowEnd) {
        return windowEnd != null ? Math.max(0, Duration.between(Instant.now(), windowEnd).getSeconds()) : 0;
    }

    private InvitationDto toDto(Invitation invitation, DonorQuestion latestQuestion) {
        BloodRequest request = invitation.getRequest();
        return InvitationDto.builder()
                .id(invitation.getId())
                .requestId(request.getId())
                .requestTitle(request.getMessage())
                .donorId(invitation.getDonor().getId())
                .donorName(donorNameFor(invitation))
                .requesterId(invitation.getRequester().getId())
                .requesterName(invitation.getRequester().fullName())
                .status(invitation.getStatus().name())
                .message(invitation.getMessage())
                .declineReason(invitation.getDeclineReason())
                .invitedAt(invitation.getInvitedAt())
                .respondedAt(invitation.getRespondedAt())
                .expiresAt(invitation.getExpiresAt())
                .neededBy(request.getNeededBy())
                // Blood request details
                .bloodGroup(request.getBloodGroup() != null ? request.getBloodGroup().name() : null)
                .urgency(request.getUrgency() != null ? request.getUrgency().name() : null)
                .requiredQuantity(request.getRequiredQuantity())
                .hospitalName(request.getHospitalName())
                .city(request.getGeoLocation() != null ? request.getGeoLocation().getCity() : null)
                .district(request.getGeoLocation() != null ? request.getGeoLocation().getDistrict() : null)
                .createdAt(request.getRequestTime() != null ? request.getRequestTime().atZone(java.time.ZoneId.systemDefault()).toInstant() : null)
                .latestQuestion(latestQuestion != null ? toQuestionDto(latestQuestion) : null)
                .build();
    }

    /**
     * Format duration in seconds to human-readable format (e.g., "5 minutes", "1 hour 30 minutes")
     */
    private String formatDuration(long seconds) {
        if (seconds < 60) {
            return seconds + " second" + (seconds != 1 ? "s" : "");
        } else if (seconds < 3600) {
            long minutes = seconds / 60;
            return minutes + " minute" + (minutes != 1 ? "s" : "");
        } else {
            long hours = seconds / 3600;
            long remainingMinutes = (seconds % 3600) / 60;
            if (remainingMinutes == 0) {
                return hours + " hour" + (hours != 1 ? "s" : "");
            } else {
                return hours + " hour" + (hours != 1 ? "s" : "") + " " +
                        remainingMinutes + " minute" + (remainingMinutes != 1 ? "s" : "");
            }
        }
    }
}
