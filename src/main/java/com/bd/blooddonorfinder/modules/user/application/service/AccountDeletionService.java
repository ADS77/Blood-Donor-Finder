package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.geo.DonorGeoRedisService;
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

    private final UserRepository userRepository;
    private final AccountCommitments accountCommitments;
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
        // Deleting now would cost the donor the credit for a donation already made
        if (accountCommitments.hasDonationUnderReview(userId)) {
            throw new InvalidOperationException(
                    "A donation is still waiting to be confirmed. You can delete your account once that is settled.");
        }
        accountCommitments.release(userId, WITHDRAWAL_REASON);

        List<UserDataEraser.StoredFile> files = userAnonymizer.anonymize(user);

        AfterCommit.run(() -> finish(userId, files, ipAddress, userAgent));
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
