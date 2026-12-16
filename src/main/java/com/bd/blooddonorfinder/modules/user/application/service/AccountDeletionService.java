package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.geo.DonorGeoRedisService;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import com.bd.blooddonorfinder.storage.StoragePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Deletes an account for good. The user row stays, without anything personal,
 * because other people's donations and chats point at it.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AccountDeletionService {

    private static final String WITHDRAWAL_REASON = "The donor deleted their account";
    private static final Set<RequestStatus> UNDER_REVIEW =
            Set.of(RequestStatus.PENDING_APPROVAL, RequestStatus.DISPUTED);
    private static final Set<RequestStatus> CANCELLABLE =
            Set.of(RequestStatus.PENDING, RequestStatus.ACCEPTED);

    private final UserRepository userRepository;
    private final BloodRequestRepository bloodRequestRepository;
    private final DonorAcceptanceRepository donorAcceptanceRepository;
    private final BloodRequestService bloodRequestService;
    private final InvitationRepository invitationRepository;
    private final ChatRepository chatRepository;
    private final UserAnonymizer userAnonymizer;
    private final TokenStorageService tokenStorageService;
    private final ElasticSearchIndexService elasticSearchIndexService;
    private final DonorGeoRedisService donorGeoRedisService;
    private final StoragePort storage;
    private final AuditService auditService;

    /** Cannot be undone. Refused while a reported donation still waits for an answer. */
    @Transactional
    public void deleteAccount(UUID userId, String ipAddress, String userAgent) {
        User user = userRepository.findByIdForUpdate(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        List<BloodRequest> acceptedRequests = findRequestsWaitingForDonor(userId);
        requireNoDonationUnderReview(userId, acceptedRequests);

        // The normal cancel and withdraw paths, so the other side is told
        acceptedRequests.forEach(request ->
                bloodRequestService.withdrawAcceptance(request.getId(), userId, WITHDRAWAL_REASON));
        bloodRequestRepository.findIdsByRequesterAndStatusIn(userId, CANCELLABLE)
                .forEach(requestId -> bloodRequestService.cancelRequest(userId, requestId));
        invitationRepository.cancelAllPendingForUser(userId);
        chatRepository.closeAllChatsForUser(userId);

        List<UserDataEraser.StoredFile> files = userAnonymizer.anonymize(user);

        AfterCommit.run(() -> finish(userId, files, ipAddress, userAgent));
    }

    private List<BloodRequest> findRequestsWaitingForDonor(UUID userId) {
        return donorAcceptanceRepository
                .findByDonorIdAndStatusOrderByAcceptedAtDesc(userId, AcceptanceStatus.ACTIVE).stream()
                .map(acceptance -> acceptance.getRequest())
                .filter(request -> !request.getStatus().isTerminal())
                .toList();
    }

    /** Deleting now would cost the donor the credit for a donation already made. */
    private void requireNoDonationUnderReview(UUID userId, List<BloodRequest> acceptedRequests) {
        boolean asRequester = bloodRequestRepository.countByRequester_IdAndStatusIn(userId, UNDER_REVIEW) > 0;
        boolean asDonor = acceptedRequests.stream()
                .filter(request -> UNDER_REVIEW.contains(request.getStatus()))
                .anyMatch(request -> request.getAcceptedDonor() != null
                        && userId.equals(request.getAcceptedDonor().getId()));
        if (asRequester || asDonor) {
            throw new InvalidOperationException(
                    "A donation is still waiting to be confirmed. You can delete your account once that is settled.");
        }
    }

    /** The account is gone by now, so one failing system must not keep the others from being cleaned up. */
    private void finish(UUID userId, List<UserDataEraser.StoredFile> files, String ipAddress, String userAgent) {
        attempt(userId, "revoke tokens", () -> tokenStorageService.revokeAllTokensForUser(userId.toString()));
        attempt(userId, "leave donor search", () -> elasticSearchIndexService.removeDonor(userId));
        attempt(userId, "forget position", () -> donorGeoRedisService.remove(userId.toString()));
        files.forEach(file -> attempt(userId, "delete file " + file.objectKey(),
                () -> storage.delete(file.bucket(), file.objectKey())));
        auditService.log(AuditEvent.ACCOUNT_DELETED, userId, ipAddress, userAgent);
        log.info("Account deleted, userId={}", userId);
    }

    private void attempt(UUID userId, String step, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Account deletion could not {}, userId={}", step, userId, e);
        }
    }
}
