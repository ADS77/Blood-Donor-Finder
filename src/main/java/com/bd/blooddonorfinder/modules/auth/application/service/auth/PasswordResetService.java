package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import com.bd.blooddonorfinder.shared.exception.AccountLockedException;
import com.bd.blooddonorfinder.shared.exception.OtpExpiredException;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpIssuanceService;
import com.bd.blooddonorfinder.modules.auth.application.dto.OtpSentResponse;
import com.bd.blooddonorfinder.modules.auth.application.dto.ForgotPasswordRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.CompletePasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetResponse;
import com.bd.blooddonorfinder.modules.auth.application.service.OtpService;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpCode;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.PasswordResetToken;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.PasswordResetTokenRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PasswordResetService {

    private static final int TOKEN_EXPIRY_MINUTES = 30;
    private static final int CODE_EXPIRY_SECONDS = 180;
    private static final String VERIFY_SCOPE = "password-reset";
    private static final SecureRandom secureRandom = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PiiTokenizer piiTokenizer;
    private final OtpService otpService;
    private final OtpIssuanceService otpIssuanceService;
    private final AuthFailureRateLimiter authFailureRateLimiter;
    private final SessionManagementService sessionManagementService;
    private final TokenStorageService tokenStorageService;
    private final AuditService auditService;

    /**
     * Sends a reset code to the account's email address. The answer is the same
     * whether or not the account exists and the code could be sent, so this
     * cannot be used to find out who has an account. Deliberately not
     * transactional: a failed send must not turn the answer into an error.
     */
    public OtpSentResponse requestCode(ForgotPasswordRequest request, String ipAddress, String userAgent) {
        findActiveUser(request.getIdentifier()).ifPresentOrElse(
                user -> sendCode(user, ipAddress, userAgent),
                () -> log.info("Password reset code requested for an unknown account, ip={}", ipAddress));
        return new OtpSentResponse(null, "If the account exists, a code was sent to its email address",
                CODE_EXPIRY_SECONDS);
    }

    private void sendCode(User user, String ipAddress, String userAgent) {
        try {
            otpIssuanceService.issue(user, OtpPurpose.PASSWORD_RESET);
            auditService.log(AuditEvent.OTP_SENT, user.getId(), ipAddress, userAgent,
                    "{\"purpose\":\"PASSWORD_RESET\"}");
        } catch (RuntimeException e) {
            log.error("Password reset code was not sent, userId={}", user.getId(), e);
        }
    }

    @Transactional
    public PasswordResetResponse initiatePasswordReset(PasswordResetRequest request, String ipAddress, String userAgent) {
        Optional<User> found = findActiveUser(request.getIdentifier());
        String subject = found.map(user -> user.getId().toString()).orElse("unknown");
        authFailureRateLimiter.checkAllowed(VERIFY_SCOPE, ipAddress, subject);
        try {
            // Same error as a wrong account, so the answer does not reveal who has one
            User user = found.orElseThrow(() -> new OtpExpiredException(
                    ErrorCode.OTP_EXPIRED, OtpService.NO_ACTIVE_OTP_MESSAGE));
            if (user.isLocked()) {
                throw new AccountLockedException(ErrorCode.ACCOUNT_LOCKED,
                        "User account is locked. Try again after: " + user.getLockedUntil());
            }
            otpService.verifyOtp(user, request.getOtpCode(), OtpPurpose.PASSWORD_RESET);
            String resetToken = createToken(user, ipAddress, userAgent);
            auditService.log(AuditEvent.PASSWORD_RESET_INITIATED, user.getId(), ipAddress, userAgent);
            log.info("Password reset initiated for user {}", user.getId());
            return new PasswordResetResponse(resetToken, TOKEN_EXPIRY_MINUTES);
        } catch (AuthException e) {
            authFailureRateLimiter.recordFailure(VERIFY_SCOPE, ipAddress, subject);
            throw e;
        }
    }

    @Transactional
    public void completePasswordReset(CompletePasswordResetRequest request) {
        PasswordResetToken resetToken = resetTokenRepository
                .findByTokenHashAndUsedAtIsNull(hashToken(request.getToken()))
                .filter(PasswordResetToken::isValid)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_REQUEST,
                        "This password reset has expired. Please request a new code."));

        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.resetFailedOtpAttempts();
        userRepository.save(user);
        resetToken.markAsUsed();
        resetTokenRepository.save(resetToken);

        // Whoever knew the old password must not stay signed in
        sessionManagementService.revokeAllSessions(user.getId());
        String userId = user.getId().toString();
        AfterCommit.run(() -> tokenStorageService.revokeAllTokensForUser(userId));

        auditService.log(AuditEvent.PASSWORD_RESET_COMPLETED, user.getId(), null, null);
        log.info("Password reset completed for user {}", user.getId());
    }

    private Optional<User> findActiveUser(String identifier) {
        return piiTokenizer.findByPlaintext(identifier.trim())
                .flatMap(token -> userRepository.findByPhoneToken(token)
                        .or(() -> userRepository.findByEmailToken(token)))
                .filter(User::isActive);
    }

    private String createToken(User user, String ipAddress, String userAgent) {
        String resetToken = generateSecureToken();
        PasswordResetToken entity = new PasswordResetToken();
        entity.setUser(user);
        entity.setTokenHash(hashToken(resetToken));
        entity.setExpiresAt(LocalDateTime.now().plusMinutes(TOKEN_EXPIRY_MINUTES));
        entity.setIpAddress(ipAddress);
        entity.setUserAgent(userAgent);
        resetTokenRepository.save(entity);
        return resetToken;
    }

    private String generateSecureToken() {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("Failed to hash token", e);
        }
    }
}
