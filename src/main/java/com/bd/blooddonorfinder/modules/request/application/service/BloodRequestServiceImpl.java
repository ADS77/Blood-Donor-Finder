package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestScope;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestDto;
import com.bd.blooddonorfinder.payload.request.BloodRequestQuery;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatService;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.es.BloodRequestSearchDocument;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
public class BloodRequestServiceImpl implements BloodRequestService {
    private final BloodRequestRepository bloodRequestRepository;
    private final DonorAcceptanceRepository donorAcceptanceRepository;
    private final InvitationRepository invitationRepository;
    private final RequestScheduleRepository scheduleRepository;
    private final UserRepository userRepository;
    private final ChatService chatService;
    private final NotificationService notificationService;
    private final BloodRequestSearchRepository bloodRequestSearchRepository;
    private final RequestDeadlinePolicy deadlinePolicy;
    private final BlockService blockService;
    private final DonationGap donationGap;
    private final DonorCommitments donorCommitments;

    /**
     * Amplification guard: every PENDING request feeds the escalation ladder
     * (re-broadcasts to widening donor circles). Without a cap one account
     * could fan out unlimited alert waves.
     */
    @Value("${app.request.max-active-per-requester:3}")
    private int maxActiveRequestsPerRequester;

    public BloodRequestServiceImpl(BloodRequestRepository bloodRequestRepository,
                                   DonorAcceptanceRepository donorAcceptanceRepository,
                                   InvitationRepository invitationRepository,
                                   RequestScheduleRepository scheduleRepository,
                                   UserRepository userRepository,
                                   ChatService chatService,
                                   NotificationService notificationService,
                                   BloodRequestSearchRepository bloodRequestSearchRepository,
                                   RequestDeadlinePolicy deadlinePolicy,
                                   BlockService blockService,
                                   DonationGap donationGap,
                                   DonorCommitments donorCommitments) {
        this.bloodRequestRepository = bloodRequestRepository;
        this.donorAcceptanceRepository = donorAcceptanceRepository;
        this.invitationRepository = invitationRepository;
        this.scheduleRepository = scheduleRepository;
        this.userRepository = userRepository;
        this.chatService = chatService;
        this.notificationService = notificationService;
        this.bloodRequestSearchRepository = bloodRequestSearchRepository;
        this.deadlinePolicy = deadlinePolicy;
        this.blockService = blockService;
        this.donationGap = donationGap;
        this.donorCommitments = donorCommitments;
    }

    @Override
    @Transactional
    public RestApiResponse<BloodRequestViewDto> createBloodRequest(UUID requesterId, BloodRequestDto bloodRequestDto) {
        User requester = userRepository.findById(requesterId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));

        // Amplification guard: escalation re-broadcasts make each new request
        // cost notifications to many donors — bound the in-flight count.
        long active = bloodRequestRepository.countByRequester_IdAndStatusIn(
                requesterId,
                List.of(RequestStatus.PENDING, RequestStatus.ACCEPTED,
                        RequestStatus.PENDING_APPROVAL, RequestStatus.DISPUTED));
        if (active >= maxActiveRequestsPerRequester) {
            log.warn("Request creation blocked for requester {}: {} request(s) already in flight",
                    requesterId, active);
            throw new AuthException(ErrorCode.RATE_LIMITED,
                    "You already have " + active + " blood request(s) in flight — resolve or cancel one first");
        }

        BloodRequest bloodRequest = new BloodRequest();
        bloodRequest.setRequester(requester);
        bloodRequest.setBloodGroup(bloodRequestDto.getNeededBloodGroup());
        bloodRequest.setGeoLocation(bloodRequestDto.getGeoLocation().toGeoLocation());
        bloodRequest.setRequiredQuantity(bloodRequestDto.getQuantity());
        bloodRequest.setStatus(RequestStatus.PENDING);
        bloodRequest.setRequestTime(LocalDateTime.now());
        bloodRequest.setMessage(bloodRequestDto.getMessage());
        bloodRequest.setHospitalName(trimToNull(bloodRequestDto.getHospitalName()));
        bloodRequest.setPatientName(trimToNull(bloodRequestDto.getPatientName()));
        bloodRequest.setInstructions(trimToNull(bloodRequestDto.getInstructions()));
        // Urgency drives the alert escalation cadence and the minimum time before expiry.
        RequestUrgency urgency = bloodRequestDto.getUrgency() != null
                ? bloodRequestDto.getUrgency() : RequestUrgency.ROUTINE;
        bloodRequest.setUrgency(urgency);
        bloodRequest.setNeededBy(bloodRequestDto.getNeededBy());
        bloodRequest.setExpiresAt(deadlinePolicy.initialDeadline(urgency, bloodRequestDto.getNeededBy()));

        BloodRequest saved = bloodRequestRepository.save(bloodRequest);
        log.debug("Blood request {} created by userId={}, urgency={}, expiresAt={}",
                saved.getId(), requesterId, urgency, saved.getExpiresAt());

        // Index to Elasticsearch for geo-search (async, best-effort)
        try {
            BloodRequestSearchDocument esDoc = BloodRequestSearchDocument.from(saved);
            bloodRequestSearchRepository.index(esDoc);
            log.debug("Indexed blood request {} to Elasticsearch", saved.getId());
        } catch (Exception e) {
            log.warn("Failed to index blood request {} to Elasticsearch: {}", saved.getId(), e.getMessage());
        }

        return RestApiResponse.success(BloodRequestViewDto.from(saved), "Blood Request Created");
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BloodRequestViewDto> listRequests(UUID callerId, BloodRequestQuery query,
                                                          int page, int size) {
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "requestTime").and(Sort.by(Sort.Direction.ASC, "id")));

        // Scope is the authorization boundary: MINE/ACCEPTED pin the person and
        // cover their whole history; OPEN is the donor feed and never does.
        Page<BloodRequest> result;
        if (query.scope() == BloodRequestScope.OPEN) {
            if (query.status() != null && query.status() != RequestStatus.PENDING) {
                return PageResponse.empty(page, size); // cannot occur in the feed
            }
            // Only requests the caller could give blood to; nothing until their group is known
            BloodGroup callerGroup = userRepository.findById(callerId).map(User::getBloodGroup).orElse(null);
            if (callerGroup == null) {
                return PageResponse.empty(page, size);
            }
            result = bloodRequestRepository.searchAcceptingDonors(
                    callerId, callerGroup.recipients(), query.bloodGroup(), query.urgency(), pageable);
        } else {
            Collection<RequestStatus> statuses = query.status() != null
                    ? List.of(query.status()) : Arrays.asList(RequestStatus.values());
            UUID requesterId = query.scope() == BloodRequestScope.MINE ? callerId : null;
            UUID acceptedDonorId = query.scope() == BloodRequestScope.ACCEPTED ? callerId : null;
            result = bloodRequestRepository.search(
                    statuses, query.bloodGroup(), query.urgency(), requesterId, acceptedDonorId, pageable);
        }

        return PageResponse.of(result, request -> BloodRequestViewDto.from(request).visibleTo(callerId));
    }

    @Override
    @Transactional(readOnly = true)
    public BloodRequestViewDto getRequest(UUID requestId, UUID callerId) {
        BloodRequest request = bloodRequestRepository.findWithParticipantsById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found"));

        boolean participant = isParticipant(request, callerId);
        if (!participant && (!request.isAcceptingDonors()
                || blockService.isBlockedBetween(callerId, request.getRequester().getId()))) {
            // Blocked, fully claimed and terminal requests belong to their participants only;
            // a silent 404 keeps ids non-enumerable.
            log.debug("User={} requested non-public request={} in state {}",
                    callerId, requestId, request.getStatus());
            throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
        }

        // Fetch invitation aggregates for the timeline
        long invitationsSent = invitationRepository.countByRequestId(requestId);
        long invitationsAccepted = invitationRepository.countByRequestIdAndStatus(requestId, "ACCEPTED");
        long invitationsDeclined = invitationRepository.countByRequestIdAndStatus(requestId, "DECLINED");
        long invitationsPending = invitationRepository.countByRequestIdAndStatus(requestId, "PENDING");

        return BloodRequestViewDto.from(request, invitationsSent, invitationsAccepted,
                invitationsDeclined, invitationsPending).visibleTo(callerId);
    }

    private static boolean isParticipant(BloodRequest request, UUID callerId) {
        return Objects.equals(callerId, request.getRequester().getId()) || request.hasDonor(callerId);
    }

    /**
     * Same ownership guard as the donation flow: other people's requests read
     * as "not found" so request ids cannot be enumerated.
     */
    @Override
    @Transactional
    public RestApiResponse<BloodRequestViewDto> cancelRequest(UUID requesterId, UUID requestId) {
        BloodRequest request = bloodRequestRepository.findForUpdateById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found"));
        if (!requesterId.equals(request.getRequester().getId())) {
            log.warn("User={} attempted to cancel request={} they did not create", requesterId, requestId);
            throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
        }
        if (!request.getStatus().allowsCancel()) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Request cannot be cancelled from state " + request.getStatus());
        }

        invitationRepository.withdrawAllPendingForRequest(requestId);
        closeRequest(request, RequestStatus.CANCELLED);
        log.info("Request {} cancelled by requester {}", requestId, requesterId);

        return RestApiResponse.success(BloodRequestViewDto.from(request), "Request cancelled");
    }

    @Override
    @Transactional
    public boolean expireRequest(UUID requestId) {
        BloodRequest request = bloodRequestRepository.findForUpdateById(requestId).orElse(null);
        if (request == null || request.getStatus() != RequestStatus.PENDING
                || request.getExpiresAt() == null || request.getExpiresAt().isAfter(LocalDateTime.now())) {
            return false; // raced or already resolved — nothing to do
        }

        invitationRepository.expireAllPendingForRequest(requestId);
        closeRequest(request, RequestStatus.EXPIRED);
        notificationService.notify(request.getRequester().getId(), NotificationType.REQUEST_EXPIRED, requestId,
                Map.of(
                        "requestId", requestId.toString(),
                        "bloodGroup", request.getBloodGroup().name()));
        return true;
    }

    /**
     * Shared tail of cancel and expiry: donors still waiting to donate are told
     * not to, every chat becomes read-only and the request leaves the search
     * index. Caller holds the row lock.
     */
    private void closeRequest(BloodRequest request, RequestStatus finalStatus) {
        UUID requestId = request.getId();
        request.setStatus(finalStatus);
        bloodRequestRepository.save(request);
        chatService.closeChatsForRequest(requestId);

        String requesterName = request.getRequester().getFirstName();
        Map<String, Object> payload = Map.of(
                "requestId", requestId.toString(),
                "reason", finalStatus.name(),
                "requesterName", requesterName != null ? requesterName : "",
                "bloodGroup", request.getBloodGroup().name());
        request.getDonorsAwaitingDonation().forEach(donor ->
                notificationService.notify(donor.getId(), NotificationType.REQUEST_CLOSED, requestId, payload));

        try {
            bloodRequestSearchRepository.delete(requestId.toString());
        } catch (Exception e) {
            log.warn("Failed to delete ES document for closed request {}: {}", requestId, e.getMessage());
        }
    }

    /**
     * Multi-donor acceptance. Multiple donors can accept a request until the
     * required quantity is met. Each donor can donate at most 1 unit.
     *
     * The request stays PENDING while it still needs more donors. Once
     * activeAcceptedCount >= requiredQuantity, the request transitions to ACCEPTED
     * (fully met). The requester is notified of each new acceptance.
     */
    @Override
    @Transactional
    public RestApiResponse<BloodRequestViewDto> acceptRequest(UUID requestId, UUID donorId) {
        // Locked: cancel, expiry and other donors' accepts wait for each other
        BloodRequest request = bloodRequestRepository.findForUpdateById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found"));
        // Locked after the request, like a settled donation does, so that two
        // accepts by one donor cannot both find them free
        User donor = userRepository.findByIdForUpdate(donorId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        if (!Boolean.TRUE.equals(donor.getIsVerified())) {
            throw new AuthException(ErrorCode.USER_NOT_VERIFIED,
                    "Only verified donors can accept requests");
        }
        donationGap.requirePassedFor(donor);
        if (!donor.canDonateTo(request.getBloodGroup())) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, cannotDonateMessage(donor, request));
        }
        if (request.getRequester().getId().equals(donorId)) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "You cannot accept your own request");
        }
        if (blockService.isBlockedBetween(donorId, request.getRequester().getId())) {
            throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
        }

        // Check if request is still accepting donors
        if (request.getStatus() == RequestStatus.ACCEPTED || request.getStatus().isTerminal()) {
            throw new AuthException(ErrorCode.REQUEST_ALREADY_ACCEPTED,
                    "This request is no longer accepting donors (status: " + request.getStatus() + ")");
        }

        // Check if this donor already accepted
        if (donorAcceptanceRepository.existsByRequestIdAndDonorIdAndStatus(
                requestId, donorId, AcceptanceStatus.ACTIVE)) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "You have already accepted this request");
        }

        // One acceptance per donor and request: no second unit, no return after withdrawing
        if (donorAcceptanceRepository.existsByRequestIdAndDonorId(requestId, donorId)) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "You have already donated to or withdrawn from this request");
        }
        donorCommitments.requireFree(donorId);

        // Check if request still needs more donors
        if (!request.needsMoreDonors()) {
            throw new AuthException(ErrorCode.REQUEST_ALREADY_ACCEPTED,
                    "This request already has enough donors");
        }

        // Create the acceptance record
        DonorAcceptance acceptance = DonorAcceptance.create(request, donor);
        donorAcceptanceRepository.save(acceptance);
        invitationRepository.acceptPendingForDonor(requestId, donorId, Instant.now());

        // Update request's acceptance count
        request.addAcceptance(acceptance);
        deadlinePolicy.restart(request);

        // Check if request is now fully met
        boolean fullyMet = request.isFullyMet();
        if (fullyMet) {
            // A donation under review keeps its status; settling it moves the request on
            if (request.getStatus() == RequestStatus.PENDING) {
                request.setStatus(RequestStatus.ACCEPTED);
            }
            // Update ES index (best-effort)
            try {
                bloodRequestSearchRepository.updateStatus(requestId.toString(), RequestStatus.ACCEPTED.name());
            } catch (Exception e) {
                log.warn("Failed to update ES status for accepted request {}: {}", requestId, e.getMessage());
            }
        }

        bloodRequestRepository.save(request);

        // Notify requester of the acceptance
        int remaining = request.getRemainingUnits();
        notificationService.notify(request.getRequester().getId(), NotificationType.REQUEST_ACCEPTED,
                requestId, Map.of(
                        "requestId", requestId.toString(),
                        "donorId", donor.getId().toString(),
                        "donorName", donor.getFirstName() != null ? donor.getFirstName() : "",
                        "chatAvailable", true,
                        "acceptedCount", request.getActiveAcceptedCount(),
                        "requiredQuantity", request.getRequiredQuantity() != null ? request.getRequiredQuantity() : 1,
                        "remainingUnits", remaining,
                        "fullyMet", fullyMet
                ));

        String message = fullyMet
                ? "Request accepted — all " + request.getRequiredQuantity() + " donors found!"
                : "Request accepted — " + remaining + " more donor(s) needed";

        log.info("Request={} accepted by donor={}, accepted={}/{}, fullyMet={}",
                requestId, donorId, request.getActiveAcceptedCount(),
                request.getRequiredQuantity(), fullyMet);

        return RestApiResponse.success(BloodRequestViewDto.from(request).visibleTo(donorId), message);
    }

    /**
     * Donor withdraws their acceptance before completing the donation.
     * Only ACTIVE acceptances can be withdrawn. After withdrawal:
     * - If request was ACCEPTED (fully met), it may need to revert to PENDING
     * - The requester is notified of the withdrawal
     * - Their chat is closed and any associated schedule is removed
     */
    @Override
    @Transactional
    public RestApiResponse<BloodRequestViewDto> withdrawAcceptance(UUID requestId, UUID donorId, String reason) {
        BloodRequest request = bloodRequestRepository.findForUpdateById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found"));

        // Find the donor's acceptance
        DonorAcceptance acceptance = donorAcceptanceRepository.findByRequestIdAndDonorId(requestId, donorId)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_REQUEST,
                        "You have not accepted this request"));

        // Can only withdraw ACTIVE acceptances
        if (acceptance.getStatus() != AcceptanceStatus.ACTIVE) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Cannot withdraw — your acceptance is already " + acceptance.getStatus());
        }

        // Check if request is in a withdrawable state
        if (request.getStatus().isTerminal()) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Cannot withdraw from a " + request.getStatus() + " request");
        }

        // A completion under review has to be approved or resolved first
        boolean completionUnderReview = request.getStatus() == RequestStatus.PENDING_APPROVAL
                || request.getStatus() == RequestStatus.DISPUTED;
        if (completionUnderReview && request.getAcceptedDonor() != null
                && donorId.equals(request.getAcceptedDonor().getId())) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Cannot withdraw — your donation is already under review");
        }

        // Withdraw the acceptance and free its unit
        acceptance.withdraw(reason);
        donorAcceptanceRepository.save(acceptance);
        request.releaseDonor(acceptance);
        chatService.closeChat(requestId, donorId);
        scheduleRepository.deleteByRequestIdAndDonorId(requestId, donorId);

        // If request was ACCEPTED and now needs more donors, revert to PENDING
        boolean revertedToPending = false;
        if (request.getStatus() == RequestStatus.ACCEPTED && request.needsMoreDonors()) {
            request.setStatus(RequestStatus.PENDING);
            deadlinePolicy.restart(request);
            revertedToPending = true;
        }
        if (request.isAcceptingDonors()) {
            // Searchable again, also while another donor's donation is reviewed (best-effort)
            try {
                bloodRequestSearchRepository.updateStatus(requestId.toString(), RequestStatus.PENDING.name());
            } catch (Exception e) {
                log.warn("Failed to update ES status for reverted request {}: {}", requestId, e.getMessage());
            }
        }

        bloodRequestRepository.save(request);

        // Notify requester of the withdrawal
        User donor = acceptance.getDonor();
        String donorName = donor.getFirstName() + " " + donor.getLastName();
        notificationService.notify(request.getRequester().getId(), NotificationType.DONOR_WITHDREW,
                requestId, Map.of(
                        "requestId", requestId.toString(),
                        "donorId", donorId.toString(),
                        "donorName", donorName,
                        "reason", reason != null ? reason : "",
                        "acceptedCount", request.getActiveAcceptedCount(),
                        "requiredQuantity", request.getRequiredQuantity() != null ? request.getRequiredQuantity() : 1,
                        "needsMoreDonors", request.needsMoreDonors(),
                        "revertedToPending", revertedToPending
                ));

        log.info("Donor={} withdrew from request={}, reason={}, revertedToPending={}",
                donorId, requestId, reason, revertedToPending);

        String message = revertedToPending
                ? "Withdrawal successful — request now needs more donors"
                : "Withdrawal successful";

        return RestApiResponse.success(BloodRequestViewDto.from(request).visibleTo(donorId), message);
    }

    private static String trimToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static String cannotDonateMessage(User donor, BloodRequest request) {
        if (donor.getBloodGroup() == null) {
            return "Add your blood group to your profile before accepting requests.";
        }
        return "Your blood group (" + donor.getBloodGroup().getDisplayName()
                + ") cannot be given to a patient who needs " + request.getBloodGroup().getDisplayName() + ".";
    }
}
