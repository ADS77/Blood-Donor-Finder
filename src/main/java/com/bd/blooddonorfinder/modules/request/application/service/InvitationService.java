package com.bd.blooddonorfinder.modules.request.application.service;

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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final BloodRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final DonorQuestionRepository questionRepository;
    private final RequestScheduleRepository scheduleRepository;
    private final GenericKafkaEventProducer eventProducer;
    private final RateLimitService rateLimitService;
    private final BloodRequestSearchRepository bloodRequestSearchRepository;

    @Value("${default.geo.search.radius:30}")
    private double defaultSearchRadiusKm;

    @Transactional
    public List<InvitationDto> sendInvitations(UUID requestId, UUID requesterId, SendInvitationRequest request) {
        // Rate limit check: 10 invitations per hour
        if (!rateLimitService.checkAndIncrementRateLimit(requesterId, RateLimitAction.SEND_INVITATION)) {
            RateLimitStatusDto status = rateLimitService.getRateLimitStatus(requesterId, RateLimitAction.SEND_INVITATION);
            long retryAfterSeconds = java.time.Duration.between(java.time.Instant.now(), status.getWindowEnd()).getSeconds();
            throw new RateLimitExceededException(
                    "Invitation limit exceeded. " + status.getRemainingCount() +
                            " remaining. Try again in " + formatDuration(retryAfterSeconds) + ".",
                    retryAfterSeconds);
        }

        BloodRequest bloodRequest = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        List<Invitation> invitations = request.getDonorIds().stream()
                .filter(donorId -> !invitationRepository.existsByRequestIdAndDonorId(requestId, donorId))
                .map(donorId -> {
                    User donor = userRepository.findById(donorId)
                            .orElseThrow(() -> new RuntimeException("Donor not found"));

                    Invitation invitation = new Invitation();
                    invitation.setRequest(bloodRequest);
                    invitation.setDonor(donor);
                    invitation.setRequester(bloodRequest.getRequester());
                    invitation.setMessage(request.getMessage());
                    invitation.setExpiresAt(Instant.now().plus(48, ChronoUnit.HOURS));

                    return invitationRepository.save(invitation);
                })
                .collect(Collectors.toList());

        log.info("Sent {} invitations for request {}", invitations.size(), requestId);

        // Publish InvitationSentEvent
        try {
            List<UUID> donorIds = invitations.stream()
                    .map(inv -> inv.getDonor().getId())
                    .collect(Collectors.toList());
            InvitationSentEvent event = InvitationSentEvent.of(
                    requestId,
                    requesterId,
                    bloodRequest.getRequester().getFirstName() + " " + bloodRequest.getRequester().getLastName(),
                    donorIds,
                    bloodRequest.getBloodGroup().toString(),
                    request.getMessage(),
                    invitations.isEmpty() ? null : invitations.get(0).getExpiresAt()
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish InvitationSentEvent for requestId: {}", requestId, e);
        }

        return invitations.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public void acceptInvitation(UUID invitationId, UUID donorId) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new RuntimeException("Invitation not found"));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new RuntimeException("Access denied");
        }

        invitation.accept();
        invitationRepository.save(invitation);
        log.info("Invitation {} accepted by donor {}", invitationId, donorId);

        // Publish InvitationAcceptedEvent
        try {
            InvitationAcceptedEvent event = InvitationAcceptedEvent.of(
                    invitationId,
                    invitation.getRequest().getId(),
                    donorId,
                    invitation.getDonor().getFirstName() + " " + invitation.getDonor().getLastName(),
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
                .orElseThrow(() -> new RuntimeException("Invitation not found"));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new RuntimeException("Access denied");
        }

        invitation.decline(request.getReason());
        invitationRepository.save(invitation);
        log.info("Invitation {} declined by donor {}", invitationId, donorId);

        // Publish InvitationDeclinedEvent
        try {
            InvitationDeclinedEvent event = InvitationDeclinedEvent.of(
                    invitationId,
                    invitation.getRequest().getId(),
                    donorId,
                    invitation.getDonor().getFirstName() + " " + invitation.getDonor().getLastName(),
                    invitation.getRequester().getId(),
                    request.getReason()
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish InvitationDeclinedEvent for invitationId: {}", invitationId, e);
        }
    }

    @Transactional(readOnly = true)
    public List<InvitationDto> getIncomingInvitations(UUID donorId) {
        List<InvitationStatus> statuses = List.of(InvitationStatus.PENDING);
        return invitationRepository.findByDonorIdAndStatusIn(donorId, statuses)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public void withdrawInvitation(UUID requestId, UUID donorId, UUID requesterId) {
        BloodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        if (!request.getRequester().getId().equals(requesterId)) {
            throw new RuntimeException("Access denied");
        }

        Invitation invitation = invitationRepository.findByRequestIdAndDonorIdAndStatus(
                        requestId, donorId, InvitationStatus.PENDING)
                .orElseThrow(() -> new RuntimeException("Invitation not found or already responded"));

        invitation.withdraw();
        invitationRepository.save(invitation);
        log.info("Invitation withdrawn for request {} and donor {}", requestId, donorId);
    }

    @Transactional(readOnly = true)
    public InvitationDto getInvitationDetail(UUID invitationId, UUID userId) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new RuntimeException("Invitation not found"));

        // Check access - either donor or requester
        if (!invitation.getDonor().getId().equals(userId) &&
                !invitation.getRequester().getId().equals(userId)) {
            throw new RuntimeException("Access denied");
        }

        return toDto(invitation);
    }

    @Transactional
    public DonorQuestionDto askQuestion(UUID invitationId, UUID donorId, String questionText) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new RuntimeException("Invitation not found"));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new RuntimeException("Access denied");
        }

        if (!invitation.isPending()) {
            throw new RuntimeException("Can only ask questions on pending invitations");
        }

        DonorQuestion question = new DonorQuestion();
        question.setInvitation(invitation);
        question.setDonor(invitation.getDonor());
        question.setRequester(invitation.getRequester());
        question.setQuestion(questionText);

        question = questionRepository.save(question);
        log.info("Question asked for invitation {} by donor {}", invitationId, donorId);

        return toQuestionDto(question);
    }

    @Transactional
    public DonorQuestionDto answerQuestion(UUID questionId, UUID requesterId, String answerText) {
        DonorQuestion question = questionRepository.findById(questionId)
                .orElseThrow(() -> new RuntimeException("Question not found"));

        if (!question.getRequester().getId().equals(requesterId)) {
            throw new RuntimeException("Access denied");
        }

        if (question.isAnswered()) {
            throw new RuntimeException("Question already answered");
        }

        question.answerQuestion(answerText);
        question = questionRepository.save(question);
        log.info("Question {} answered by requester {}", questionId, requesterId);

        return toQuestionDto(question);
    }

    @Transactional
    public ScheduleDto scheduleRequest(UUID requestId, UUID requesterId, ScheduleDto scheduleDto) {
        BloodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        if (!request.getRequester().getId().equals(requesterId)) {
            throw new RuntimeException("Access denied");
        }

        if (request.getAcceptedDonor() == null) {
            throw new RuntimeException("Request must have an accepted donor to schedule");
        }

        RequestSchedule schedule = scheduleRepository.findByRequestIdAndDonorId(
                        requestId, request.getAcceptedDonor().getId())
                .orElse(new RequestSchedule());

        schedule.setRequest(request);
        schedule.setDonor(request.getAcceptedDonor());
        schedule.setRequester(request.getRequester());
        schedule.setScheduledTime(scheduleDto.getScheduledTime());
        schedule.setLocationName(scheduleDto.getLocationName());
        schedule.setLocationAddress(scheduleDto.getLocationAddress());
        schedule.setLocationLatitude(scheduleDto.getLocationLatitude());
        schedule.setLocationLongitude(scheduleDto.getLocationLongitude());
        schedule.setNotes(scheduleDto.getNotes());

        schedule = scheduleRepository.save(schedule);
        log.info("Schedule created/updated for request {} by requester {}", requestId, requesterId);

        return toScheduleDto(schedule);
    }

    @Transactional
    public void renotifyDonors(UUID requestId, UUID requesterId) {
        // Rate limit: 1 renotification per 30 minutes
        if (!rateLimitService.checkAndIncrementRateLimit(requesterId, RateLimitAction.RENOTIFY_DONORS)) {
            RateLimitStatusDto status = rateLimitService.getRateLimitStatus(requesterId, RateLimitAction.RENOTIFY_DONORS);
            long retryAfterSeconds = java.time.Duration.between(java.time.Instant.now(), status.getWindowEnd()).getSeconds();
            throw new RateLimitExceededException(
                    "Renotification too soon. Try again in " + formatDuration(retryAfterSeconds) + ".",
                    retryAfterSeconds);
        }

        BloodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        if (!request.getRequester().getId().equals(requesterId)) {
            throw new RuntimeException("Access denied");
        }

        // Get all pending invitations for this request
        List<Invitation> pendingInvitations = invitationRepository.findByRequestIdAndStatus(
                requestId, InvitationStatus.PENDING);

        if (pendingInvitations.isEmpty()) {
            log.info("No pending invitations to renotify for request {}", requestId);
            return;
        }

        // Publish renotification event
        try {
            List<UUID> donorIds = pendingInvitations.stream()
                    .map(inv -> inv.getDonor().getId())
                    .collect(Collectors.toList());

            InvitationSentEvent event = InvitationSentEvent.of(
                    requestId,
                    requesterId,
                    request.getRequester().getFirstName() + " " + request.getRequester().getLastName(),
                    donorIds,
                    request.getBloodGroup().toString(),
                    "Reminder: " + request.getMessage(),
                    null
            );
            eventProducer.publishEvent(event);
            log.info("Renotified {} donors for request {}", donorIds.size(), requestId);
        } catch (Exception e) {
            log.error("Failed to publish renotification event for requestId: {}", requestId, e);
            throw new RuntimeException("Failed to send renotification");
        }
    }

    @Transactional(readOnly = true)
    public List<BloodRequestSearchDocument> getNearbyRequests(UUID donorId, Double latitude, Double longitude, Double radiusKm) {
        User donor = userRepository.findById(donorId)
                .orElseThrow(() -> new RuntimeException("Donor not found"));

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

        double effectiveRadius = radiusKm != null && radiusKm > 0 ? radiusKm : defaultSearchRadiusKm;

        log.info("Searching nearby requests for donor {}: location=({},{}) radius={}km bloodGroup={}",
                donorId, effectiveLat, effectiveLon, effectiveRadius, donor.getBloodGroup());

        return bloodRequestSearchRepository.findNearbyPending(
                effectiveLat,
                effectiveLon,
                effectiveRadius,
                donor.getBloodGroup(),
                20
        );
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

    private InvitationDto toDto(Invitation invitation) {
        return InvitationDto.builder()
                .id(invitation.getId())
                .requestId(invitation.getRequest().getId())
                .requestTitle(invitation.getRequest().getMessage())
                .donorId(invitation.getDonor().getId())
                .donorName(invitation.getDonor().getFirstName() + " " + invitation.getDonor().getLastName())
                .requesterId(invitation.getRequester().getId())
                .requesterName(invitation.getRequester().getFirstName() + " " + invitation.getRequester().getLastName())
                .status(invitation.getStatus().name())
                .message(invitation.getMessage())
                .declineReason(invitation.getDeclineReason())
                .invitedAt(invitation.getInvitedAt())
                .respondedAt(invitation.getRespondedAt())
                .expiresAt(invitation.getExpiresAt())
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
