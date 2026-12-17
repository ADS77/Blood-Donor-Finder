package com.bd.blooddonorfinder.modules.admin.application.service;

import com.bd.blooddonorfinder.modules.user.application.service.AccountCommitments;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.geo.DonorGeoRedisService;
import com.bd.blooddonorfinder.modules.admin.application.dto.AccountStatusDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.SuspendedPersonDto;
import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.AccountSuspensionRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Admins suspend an account, which signs the person out and hides them, and lift that again. */
@Service
@Slf4j
@RequiredArgsConstructor
public class AccountSuspensionService {

    private static final int MAX_LISTED = 100;
    private static final String WITHDRAWAL_REASON = "The donor's account is no longer active";

    private final UserRepository userRepository;
    private final AccountSuspensionRepository suspensionRepository;
    private final AccountCommitments accountCommitments;
    private final ElasticSearchIndexService elasticSearchIndexService;
    private final DonorGeoRedisService donorGeoRedisService;
    private final TokenStorageService tokenStorageService;

    /** Latest first. */
    @Transactional(readOnly = true)
    public List<SuspendedPersonDto> findSuspended() {
        return suspensionRepository.findByLiftedAtIsNullOrderBySuspendedAtDesc(PageRequest.of(0, MAX_LISTED)).stream()
                .map(SuspendedPersonDto::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountStatusDto status(UUID userId) {
        return statusOf(userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found")));
    }

    /**
     * Search is updated before the change is saved. If that fails the change
     * fails too, so nobody is called suspended while others still find them.
     */
    @Transactional
    public AccountStatusDto suspend(UUID adminId, UUID userId, String reason) {
        User user = lockActiveAccount(userId);
        if (isSystemAdmin(user)) {
            throw new InvalidOperationException("Admins can't be suspended");
        }
        if (user.isSuspended()) {
            throw new InvalidOperationException("This account is already suspended");
        }
        user.setSuspended(true);
        suspensionRepository.saveAndFlush(
                AccountSuspension.start(user, userRepository.getReferenceById(adminId), reason.trim()));
        accountCommitments.release(userId, WITHDRAWAL_REASON);
        elasticSearchIndexService.removeDonor(userId);
        donorGeoRedisService.remove(userId.toString());

        // Last, so nobody signs in again in between
        AfterCommit.run(() -> signOut(userId));
        log.info("Admin={} suspended user={}", adminId, userId);
        return statusOf(user);
    }

    /** The person can sign in and be found again. What was cancelled stays cancelled. */
    @Transactional
    public AccountStatusDto lift(UUID adminId, UUID userId, String reason) {
        User user = lockActiveAccount(userId);
        AccountSuspension suspension = suspensionRepository.findByUserIdAndLiftedAtIsNull(userId)
                .orElseThrow(() -> new InvalidOperationException("This account is not suspended"));
        suspension.lift(userRepository.getReferenceById(adminId), reason.trim());
        user.setSuspended(false);
        suspensionRepository.saveAndFlush(suspension);
        elasticSearchIndexService.partialUpdateProfile(user);
        log.info("Admin={} lifted the suspension of user={}", adminId, userId);
        return statusOf(user);
    }

    private User lockActiveAccount(UUID userId) {
        return userRepository.findByIdForUpdate(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
    }

    /** The change is saved by now. Without this the person stays signed in until their access token expires. */
    private void signOut(UUID userId) {
        try {
            tokenStorageService.revokeAllTokensForUser(userId.toString());
        } catch (RuntimeException e) {
            log.error("Could not sign out suspended user={}", userId, e);
        }
    }

    private AccountStatusDto statusOf(User user) {
        return AccountStatusDto.of(user, suspensionRepository.findByUserIdOrderBySuspendedAtDesc(user.getId()));
    }

    private static boolean isSystemAdmin(User user) {
        return user.getRoles().stream().anyMatch(role -> AppPermissions.ROLE_SYSTEM_ADMIN.equals(role.getName()));
    }
}
