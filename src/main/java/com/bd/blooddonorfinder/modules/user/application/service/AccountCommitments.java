package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Everything other people are waiting for from someone who deletes their account or is suspended. */
@Component
@RequiredArgsConstructor
public class AccountCommitments {

    private static final Set<RequestStatus> UNDER_REVIEW =
            Set.of(RequestStatus.PENDING_APPROVAL, RequestStatus.DISPUTED);
    private static final Set<RequestStatus> CANCELLABLE =
            Set.of(RequestStatus.PENDING, RequestStatus.ACCEPTED);

    private final BloodRequestRepository bloodRequestRepository;
    private final DonorAcceptanceRepository donorAcceptanceRepository;
    private final BloodRequestService bloodRequestService;
    private final InvitationRepository invitationRepository;
    private final ChatRepository chatRepository;

    /** Whether a reported donation, given or received, still waits for an answer. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasDonationUnderReview(UUID userId) {
        return bloodRequestRepository.countByRequester_IdAndStatusIn(userId, UNDER_REVIEW) > 0
                || findRequestsWaitingForDonor(userId).stream()
                .anyMatch(request -> isDonationUnderReview(request, userId));
    }

    /**
     * Uses the normal cancel and withdraw paths, so the other side is told.
     * Donations under review stay as they are: somebody already gave blood.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(UUID userId, String withdrawalReason) {
        findRequestsWaitingForDonor(userId).stream()
                .filter(request -> !isDonationUnderReview(request, userId))
                .forEach(request ->
                        bloodRequestService.withdrawAcceptance(request.getId(), userId, withdrawalReason));
        bloodRequestRepository.findIdsByRequesterAndStatusIn(userId, CANCELLABLE)
                .forEach(requestId -> bloodRequestService.cancelRequest(userId, requestId));
        invitationRepository.cancelAllPendingForUser(userId);
        chatRepository.closeAllChatsForUser(userId);
    }

    private List<BloodRequest> findRequestsWaitingForDonor(UUID userId) {
        return donorAcceptanceRepository
                .findByDonorIdAndStatusOrderByAcceptedAtDesc(userId, AcceptanceStatus.ACTIVE).stream()
                .map(DonorAcceptance::getRequest)
                .filter(request -> !request.getStatus().isTerminal())
                .toList();
    }

    private static boolean isDonationUnderReview(BloodRequest request, UUID donorId) {
        return UNDER_REVIEW.contains(request.getStatus()) && request.getAcceptedDonor() != null
                && donorId.equals(request.getAcceptedDonor().getId());
    }
}
