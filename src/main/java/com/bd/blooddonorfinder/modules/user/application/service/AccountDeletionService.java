package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.auth.domain.repository.OtpCodeRepository;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.UserSessionRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.notification.domain.repository.NotificationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserBlockRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * GDPR-compliant account deletion service.
 * Performs soft-delete with PII anonymization and cascading cleanup.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AccountDeletionService {

    private static final String DELETED_USER_PREFIX = "deleted_user_";
    private static final String ANONYMIZED_EMAIL_DOMAIN = "@deleted.local";

    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final NotificationRepository notificationRepository;
    private final InvitationRepository invitationRepository;
    private final BloodRequestRepository bloodRequestRepository;
    private final UserBlockRepository userBlockRepository;
    private final OtpCodeRepository otpCodeRepository;
    private final UserSessionRepository userSessionRepository;
    private final BloodRequestSearchRepository bloodRequestSearchRepository;
    private final AuditService auditService;
    private final StringRedisTemplate redisTemplate;

    /**
     * Soft-deletes a user account with PII anonymization.
     * This operation is IRREVERSIBLE.
     *
     * @param userId the user ID to delete
     * @param ipAddress the IP address of the request (for audit)
     * @param userAgent the user agent of the request (for audit)
     */
    @Transactional
    public void deleteAccount(UUID userId, String ipAddress, String userAgent) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!user.isActive()) {
            log.warn("Account deletion requested for already-inactive user: {}", userId);
            return;
        }

        log.info("Starting account deletion for userId={}", userId);
        auditService.log(AuditEvent.ACCOUNT_DELETION_REQUESTED, userId, ipAddress, userAgent,
                "{\"status\":\"started\"}");

        try {
            LocalDateTime now = LocalDateTime.now();

            // 1. Close active chats
            int closedChats = chatRepository.closeAllChatsForUser(userId);
            log.debug("Closed {} chats for user {}", closedChats, userId);

            // 2. Cancel pending invitations (sent and received)
            int cancelledInvitations = invitationRepository.cancelAllPendingForUser(userId);
            log.debug("Cancelled {} invitations for user {}", cancelledInvitations, userId);

            // 3. Mark pending blood requests as cancelled
            int cancelledRequests = bloodRequestRepository.cancelAllPendingForUser(userId);
            log.debug("Cancelled {} requests for user {}", cancelledRequests, userId);

            // 4. Delete notifications
            int deletedNotifications = notificationRepository.deleteAllForUser(userId);
            log.debug("Deleted {} notifications for user {}", deletedNotifications, userId);

            // 5. Clear blocked users (both directions)
            userBlockRepository.deleteAllForUser(userId);
            log.debug("Cleared blocked user relationships for user {}", userId);

            // 6. Delete OTP codes
            otpCodeRepository.deleteAllForUser(userId);
            log.debug("Deleted OTP codes for user {}", userId);

            // 7. Revoke all sessions
            userSessionRepository.revokeAllForUser(userId, now);
            log.debug("Revoked all sessions for user {}", userId);

            // 8. Clear Redis cache entries
            clearRedisEntries(userId);

            // 9. Anonymize PII and soft-delete
            anonymizeUser(user);
            userRepository.save(user);

            // 10. Update Elasticsearch indices
            updateSearchIndices(userId);

            auditService.log(AuditEvent.ACCOUNT_DELETED, userId, ipAddress, userAgent,
                    "{\"status\":\"completed\",\"closedChats\":" + closedChats +
                            ",\"cancelledInvitations\":" + cancelledInvitations +
                            ",\"cancelledRequests\":" + cancelledRequests + "}");

            log.info("Account deletion completed for userId={}", userId);

        } catch (Exception e) {
            log.error("Account deletion failed for userId={}: {}", userId, e.getMessage(), e);
            auditService.log(AuditEvent.ACCOUNT_DELETION_FAILED, userId, ipAddress, userAgent,
                    "{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}");
            throw new RuntimeException("Account deletion failed", e);
        }
    }

    /**
     * Anonymizes all PII fields on the user record.
     */
    private void anonymizeUser(User user) {
        String anonymousId = DELETED_USER_PREFIX + UUID.randomUUID().toString().substring(0, 8);

        // Clear identifiable fields
        user.setFirstName(anonymousId);
        user.setLastName(null);
        user.setActive(false);
        user.setIsVerified(false);
        user.setIsAvailable(false);

        // Clear PII tokens (the tokens themselves are not deleted to maintain referential integrity,
        // but the user record no longer references them)
        user.setEmailToken(null);
        user.setPhoneToken(null);

        // Clear location data
        if (user.getGeoLocation() != null) {
            user.getGeoLocation().setAddress(null);
            user.getGeoLocation().setCity(null);
            user.getGeoLocation().setDistrict(null);
            user.getGeoLocation().setZipcode(null);
            user.getGeoLocation().setLatitude(null);
            user.getGeoLocation().setLongitude(null);
        }

        // Mark deletion timestamp
        user.setUpdatedAt(LocalDateTime.now());

        log.debug("Anonymized user record for userId={}", user.getId());
    }

    /**
     * Clears Redis entries associated with the user.
     */
    private void clearRedisEntries(UUID userId) {
        try {
            // Clear rate limit keys
            redisTemplate.delete("chat:rl:" + userId);
            redisTemplate.delete("auth:failure:" + userId);

            // Clear cached profile
            String profileKey = "sondhan::user_profiles::" + userId;
            redisTemplate.delete(profileKey);

            // Clear geo cache (if using Redis GEO)
            String geoKey = "geo:donors";
            redisTemplate.opsForZSet().remove(geoKey, userId.toString());

            log.debug("Cleared Redis entries for user {}", userId);
        } catch (Exception e) {
            log.warn("Failed to clear some Redis entries for user {}: {}", userId, e.getMessage());
            // Non-fatal: Redis cleanup failure shouldn't block deletion
        }
    }

    /**
     * Updates Elasticsearch indices to remove/anonymize user data.
     */
    private void updateSearchIndices(UUID userId) {
        try {
            // Remove user's blood requests from search index
            // The actual ES operations are handled by the repository
            bloodRequestSearchRepository.delete(userId.toString());

            log.debug("Updated search indices for user {}", userId);
        } catch (Exception e) {
            log.warn("Failed to update search indices for user {}: {}", userId, e.getMessage());
            // Non-fatal: ES cleanup can be reconciled later
        }
    }
}
