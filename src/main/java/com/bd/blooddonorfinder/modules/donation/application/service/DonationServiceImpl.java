package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorRecordSync;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationConfirmation;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import java.util.Set;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.modules.request.application.service.RequestDeadlinePolicy;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatService;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationApprovalRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationCompleteRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDisputeRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDto;
import com.bd.blooddonorfinder.payload.response.DonorStatsDto;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A request may need several donors, but one completion is reviewed at a time:
 * {@code acceptedDonor} and the completion fields on the request describe it.
 * Approving settles that donor's unit and reopens the request for the next one
 * until every unit is donated.
 *
 * Race-safety: these transitions change the request, the acceptance and the
 * donation record together, so they lock the request row first. The unique
 * constraint on donation_record (request, donor) is the second net.
 */
@Service
@Slf4j
public class DonationServiceImpl implements DonationService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final long FUTURE_TOLERANCE_SECONDS = 300;

    private final BloodRequestRepository bloodRequestRepository;
    private final DonorAcceptanceRepository donorAcceptanceRepository;
    private final DonationRecordRepository donationRecordRepository;
    private final BloodRequestSearchRepository bloodRequestSearchRepository;
    private final UserRepository userRepository;
    private final ChatService chatService;
    private final NotificationService notificationService;
    private final RequestDeadlinePolicy deadlinePolicy;
    private final DonorRecordSync donorRecordSync;
    private final DonationRatingService donationRatingService;
    private final RewardEvents rewardEvents;
    private final long futureToleranceSeconds;

    public DonationServiceImpl(BloodRequestRepository bloodRequestRepository,
                               DonorAcceptanceRepository donorAcceptanceRepository,
                               DonationRecordRepository donationRecordRepository,
                               BloodRequestSearchRepository bloodRequestSearchRepository,
                               UserRepository userRepository,
                               ChatService chatService,
                               NotificationService notificationService,
                               RequestDeadlinePolicy deadlinePolicy,
                               DonorRecordSync donorRecordSync,
                               DonationRatingService donationRatingService,
                               RewardEvents rewardEvents,
                               @Value("${app.donation.future-tolerance-seconds:300}") long futureToleranceSeconds) {
        this.bloodRequestRepository = bloodRequestRepository;
        this.donorAcceptanceRepository = donorAcceptanceRepository;
        this.donationRecordRepository = donationRecordRepository;
        this.bloodRequestSearchRepository = bloodRequestSearchRepository;
        this.userRepository = userRepository;
        this.chatService = chatService;
        this.notificationService = notificationService;
        this.deadlinePolicy = deadlinePolicy;
        this.donorRecordSync = donorRecordSync;
        this.donationRatingService = donationRatingService;
        this.rewardEvents = rewardEvents;
        this.futureToleranceSeconds = futureToleranceSeconds;
    }

    // ── donor: mark donation complete ───────────────────────────────────

    @Override
    @Transactional
    public DonationDto markComplete(UUID donorId, UUID requestId, DonationCompleteRequest body) {
        BloodRequest request = lockRequest(requestId);
        User donor = requireDonorAwaitingCompletion(request, donorId);
        if (request.getStatus() == RequestStatus.PENDING_APPROVAL
                && !donorId.equals(request.getAcceptedDonor().getId())) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Another donor's donation is awaiting confirmation — try again once it is confirmed");
        }
        // PENDING too: a donor need not wait until every other unit has a donor
        if (request.getStatus() != RequestStatus.PENDING && request.getStatus() != RequestStatus.ACCEPTED) {
            throw wrongState(request.getStatus(), "complete");
        }

        Instant donatedAt = body != null && body.getDonatedAt() != null
                ? body.getDonatedAt() : Instant.now();
        if (donatedAt.isAfter(Instant.now().plusSeconds(futureToleranceSeconds))) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "donatedAt cannot be in the future");
        }
        String notes = body != null ? body.getNotes() : null;

        request.claimCompletion(donor, donatedAt, notes, Instant.now());
        bloodRequestRepository.save(request);
        log.info("Donor={} marked request={} complete (donatedAt={})", donorId, requestId, donatedAt);

        // post-commit: badge + feed entry for the requester
        notificationService.notify(request.getRequester().getId(), NotificationType.DONATION_COMPLETED,
                requestId, Map.of(
                        "requestId", requestId.toString(),
                        "donorId", donorId.toString(),
                        "donatedAt", donatedAt.toEpochMilli(),
                        "notes", notes != null ? notes : ""));
        return toDto(requestId, request, donatedAt, null, null);
    }

    // ── requester: approve / dispute ────────────────────────────────────

    @Override
    @Transactional
    public DonationDto approve(UUID requesterId, UUID requestId, DonationApprovalRequest body) {
        BloodRequest request = requireOwnedBy(lockRequest(requestId), requesterId);
        if (request.getStatus() != RequestStatus.PENDING_APPROVAL) {
            throw wrongState(request.getStatus(), "approve");
        }

        Integer rating = body != null ? body.getRating() : null;
        String review = body != null ? body.getReview() : null;
        Long totalDonations = request.getAcceptedDonor().getTotalDonations();

        recordClaimAnswered(request);
        DonationDto donation = settleClaim(request, DonationConfirmation.REQUESTER, rating, review, Map.of(
                "requestId", requestId.toString(),
                "totalDonations", totalDonations != null ? totalDonations + 1 : 1L));
        if (request.getStatus() == RequestStatus.FULFILLED) {
            rewardEvents.record(RewardEventType.REQUEST_COMPLETED, requestId);
        }
        log.info("Request={} donation approved by requester={} (rating={}, status={})",
                requestId, requesterId, rating, request.getStatus());
        return donation;
    }

    @Override
    @Transactional
    public DonationDto dispute(UUID requesterId, UUID requestId, DonationDisputeRequest body) {
        BloodRequest request = requireOwnedBy(lockRequest(requestId), requesterId);
        if (request.getStatus() != RequestStatus.PENDING_APPROVAL) {
            throw wrongState(request.getStatus(), "dispute");
        }
        String reason = body.getReason();

        recordClaimAnswered(request);
        request.disputeCompletion(reason, Instant.now());
        bloodRequestRepository.save(request);
        log.warn("Request={} completion disputed by requester={}", requestId, requesterId);

        notificationService.notify(request.getAcceptedDonor().getId(),
                NotificationType.DONATION_DISPUTED, requestId, Map.of(
                        "requestId", requestId.toString(),
                        "reason", reason));

        return toDto(requestId, request, request.getDonatedAt(), null, null);
    }

    // ── queries ─────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public DonorStatsDto getStats(UUID donorId) {
        var user = userRepository.findById(donorId)
                .orElseThrow(() -> new AuthException(ErrorCode.USER_NOT_FOUND, "User not found"));
        long ratingCount = user.getRatingCount() != null ? user.getRatingCount() : 0;
        double rating = user.getRating() != null ? user.getRating() : 0.0;
        return new DonorStatsDto(donorId, user.getTotalDonations(), rating, ratingCount);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonationDto> myHistory(UUID donorId, Long beforeEpochMs, Integer size) {
        int pageSize = size != null && size > 0 ? Math.min(size, MAX_PAGE_SIZE) : 30;
        PageRequest page = PageRequest.of(0, pageSize);
        List<DonationRecord> history = beforeEpochMs == null
                ? donationRecordRepository.findDonorHistory(donorId, page)
                : donationRecordRepository.findDonorHistoryBefore(
                        donorId, Instant.ofEpochMilli(beforeEpochMs), page);
        Set<UUID> rateable = donationRatingService.findRateable(donorId, history);
        return history.stream().map(donation -> toDto(donation, rateable.contains(donation.getId()))).toList();
    }

    // ── system: auto-approve stale claims ───────────────────────────────

    @Override
    @Transactional
    public void autoApprove(UUID requestId) {
        BloodRequest request = bloodRequestRepository.findForUpdateById(requestId).orElse(null);
        if (request == null || request.getStatus() != RequestStatus.PENDING_APPROVAL
                || request.getAcceptedDonor() == null) {
            return; // raced or already resolved — nothing to do
        }
        settleClaim(request, DonationConfirmation.AUTOMATIC, null, null, Map.of(
                "requestId", requestId.toString(),
                "autoConfirmed", true));
    }

    @Override
    @Transactional
    public DonationDto adminResolve(UUID requestId, boolean approve, String note) {
        BloodRequest request = lockRequest(requestId);
        if (request.getStatus() != RequestStatus.DISPUTED) {
            throw wrongState(request.getStatus(), "resolve");
        }
        if (request.getAcceptedDonor() == null) {
            throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
        }
        request.setAdminNote(note);
        DonationDto donation = approve
                ? settleClaim(request, DonationConfirmation.ADMIN, null, null, Map.of(
                        "requestId", requestId.toString(),
                        "adminResolved", true,
                        "note", note != null ? note : ""))
                : rejectClaim(request, note);
        // An approved donor hears it as DONATION_APPROVED, a rejected one in rejectClaim
        tellAboutResolution(request, request.getRequester().getId(), "REQUESTER", approve, note);
        log.info("Admin resolved dispute for request={}: {} (note={})", requestId,
                approve ? "APPROVED" : "REJECTED", note);
        return donation;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonationDto> getPendingCompletions(UUID requesterId, Integer size) {
        int pageSize = size != null && size > 0 ? Math.min(size, MAX_PAGE_SIZE) : 30;
        PageRequest page = PageRequest.of(0, pageSize);

        var requests = bloodRequestRepository.search(
                List.of(RequestStatus.PENDING_APPROVAL),
                null,
                null,
                requesterId,
                null,
                page
        );

        return requests.stream()
                .map(request -> toDto(
                        request.getId(),
                        request,
                        request.getDonatedAt() != null ? request.getDonatedAt() : Instant.now(),
                        null,
                        null))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DonationDto getCompletionDetail(UUID requesterId, UUID requestId) {
        BloodRequest request = loadForRequester(requesterId, requestId);
        if (request.getStatus() != RequestStatus.PENDING_APPROVAL) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Request is not pending approval");
        }
        Instant donatedAt = request.getDonatedAt() != null ? request.getDonatedAt() : Instant.now();
        return toDto(requestId, request, donatedAt, null, null);
    }

    /**
     * Shared tail of every approval: donation_record, donor counters and
     * notification, then FULFILLED with the chat closed, or reopened when other
     * donors still have to donate. Caller holds the row lock.
     */
    private DonationDto settleClaim(BloodRequest request, DonationConfirmation confirmation, Integer rating,
                                    String review, Map<String, Object> payload) {
        User donor = request.getAcceptedDonor();
        if (request.getDonatedAt() == null) {
            request.setDonatedAt(Instant.now());
        }
        Instant donatedAt = request.getDonatedAt();

        userRepository.recordDonation(donor.getId(), toLocalDateTime(donatedAt));
        donorRecordSync.recordChanged(donor.getId());

        DonationRecord record = new DonationRecord();
        record.setRequest(request);
        record.setDonor(donor);
        record.setRequester(request.getRequester());
        record.setBloodGroup(request.getBloodGroup());
        record.setDonatedAt(donatedAt);
        record.setConfirmation(confirmation);
        record.setReview(rating == null ? review : null); // a review with stars stays hidden with them
        record = donationRecordRepository.save(record);
        if (rating != null) {
            donationRatingService.rateWhileConfirming(record, rating, review);
        }

        rewardEvents.record(RewardEventType.DONATION_CONFIRMED, record.getId());

        // Built first: settling clears the completion fields for the next donor
        DonationDto donation = toDto(request.getId(), request, donatedAt, rating, review);
        request.settleCompletion(Instant.now());
        saveTransition(request);

        notificationService.notify(donor.getId(), NotificationType.DONATION_APPROVED, record.getId(), payload);
        return donation;
    }

    /**
     * Admin rejected the claim. A request for several units only loses this
     * donor and carries on; a request for one unit is cancelled.
     */
    private DonationDto rejectClaim(BloodRequest request, String note) {
        User donor = request.getAcceptedDonor();
        DonationDto donation = toDto(request.getId(), request, request.getDonatedAt(), null, null);

        Optional<DonorAcceptance> claim = request.getAcceptances().stream()
                .filter(a -> a.isActive() && a.getDonor().getId().equals(donor.getId()))
                .findFirst();
        if (claim.isPresent() && request.needsSeveralDonors()) {
            claim.get().withdraw("Completion rejected by support");
            request.releaseDonor(claim.get());
            chatService.closeChat(request.getId(), donor.getId());
            request.reopenForRemainingDonors();
        } else {
            request.setStatus(RequestStatus.CANCELLED);
        }
        saveTransition(request);

        tellAboutResolution(request, donor.getId(), "DONOR", false, note);
        return donation;
    }

    /** @param role what the reader was in the donation */
    private void tellAboutResolution(BloodRequest request, UUID userId, String role, boolean approved, String note) {
        notificationService.notify(userId, NotificationType.DISPUTE_RESOLVED, request.getId(), Map.of(
                "requestId", request.getId().toString(),
                "role", role,
                "resolution", approved ? "APPROVED" : "REJECTED",
                "requestStatus", request.getStatus().name(),
                "note", note != null ? note : ""));
    }

    /** Before the claim is settled, which clears when it was made. */
    private void recordClaimAnswered(BloodRequest request) {
        if (request.getCompletionRequestedAt() != null) {
            rewardEvents.record(RewardEventType.CLAIM_ANSWERED, request.getId(), request.getCompletionRequestedAt());
        }
    }

    private void saveTransition(BloodRequest request) {
        if (request.getStatus() == RequestStatus.PENDING) {
            deadlinePolicy.restart(request);
        }
        bloodRequestRepository.save(request);
        if (request.getStatus() == RequestStatus.FULFILLED || request.getStatus() == RequestStatus.CANCELLED) {
            chatService.closeChatsForRequest(request.getId());
        }
        if (request.getStatus() == RequestStatus.PENDING) {
            // Searchable again, because a unit still needs a donor (best-effort)
            try {
                bloodRequestSearchRepository.updateStatus(request.getId().toString(), RequestStatus.PENDING.name());
            } catch (Exception e) {
                log.warn("Failed to update ES status for reopened request {}: {}", request.getId(), e.getMessage());
            }
        }
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private BloodRequest lockRequest(UUID requestId) {
        return bloodRequestRepository.findForUpdateById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found"));
    }

    /** The caller as a donor who accepted this request and has not donated yet. */
    private User requireDonorAwaitingCompletion(BloodRequest request, UUID donorId) {
        UUID requestId = request.getId();
        Optional<DonorAcceptance> acceptance =
                donorAcceptanceRepository.findByRequestIdAndDonorId(requestId, donorId);
        if (acceptance.isPresent() && acceptance.get().isActive()) {
            return acceptance.get().getDonor();
        }
        if (acceptance.isPresent() && acceptance.get().isDonated()) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "Your donation is already confirmed");
        }
        // Requests accepted before V76 have no acceptance row, only acceptedDonor
        User acceptedDonor = request.getAcceptedDonor();
        if (acceptance.isEmpty() && acceptedDonor != null && donorId.equals(acceptedDonor.getId())) {
            return acceptedDonor;
        }
        // silent 404 — never reveal another donor's claim
        log.warn("User={} attempted to complete request={} they did not accept", donorId, requestId);
        throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
    }

    private BloodRequest loadForRequester(UUID requesterId, UUID requestId) {
        return requireOwnedBy(bloodRequestRepository.findWithParticipantsById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found")), requesterId);
    }

    private BloodRequest requireOwnedBy(BloodRequest request, UUID requesterId) {
        if (!requesterId.equals(request.getRequester().getId())) {
            log.warn("User={} attempted to review request={} they did not create", requesterId, request.getId());
            throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
        }
        return request;
    }

    private AuthException wrongState(RequestStatus current, String action) {
        log.debug("Cannot {} request in state {}", action, current);
        return new AuthException(ErrorCode.INVALID_REQUEST,
                "Donation cannot be " + action + "d from state " + current);
    }

    private DonationDto toDto(UUID requestId, BloodRequest request, Instant donatedAt,
                              Integer rating, String review) {
        return new DonationDto(
                requestId,
                requestId,
                request.getAcceptedDonor() != null ? request.getAcceptedDonor().getId() : null,
                request.getRequester().getId(),
                request.getBloodGroup().name(),
                donatedAt != null ? donatedAt.toEpochMilli() : 0L,
                rating,
                review,
                false);
    }

    private DonationDto toDto(DonationRecord record, boolean canRate) {
        return new DonationDto(
                record.getId(),
                record.getRequest().getId(),
                record.getDonor().getId(),
                record.getRequester().getId(),
                record.getBloodGroup().name(),
                record.getDonatedAt().toEpochMilli(),
                record.getRating(),
                record.getReview(),
                canRate);
    }

    private static LocalDateTime toLocalDateTime(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }
}
