package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.auth.application.dto.CompletePasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetResponse;
import com.bd.blooddonorfinder.modules.auth.application.service.OtpService;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpCode;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.PasswordResetToken;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.auth.domain.repository.OtpCodeRepository;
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
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepository userRepository;
    private final OtpCodeRepository otpCodeRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PiiTokenizer piiTokenizer;
    private final OtpService otpService;
    private final SessionManagementService sessionManagementService;
    private final AuditService auditService;

    private static final int TOKEN_EXPIRY_MINUTES = 30;
    private static final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public PasswordResetResponse initiatePasswordReset(PasswordResetRequest request, String ipAddress, String userAgent) {
        // Find user by encrypted phone/email using PII token system
        PiiToken piiToken = piiTokenizer.findByPlaintext(request.getIdentifier())
                .orElseThrow(() -> new AuthException(ErrorCode.USER_NOT_FOUND,
                        "No account found with this email or phone")); // Generic message prevents user enumeration

        User user = userRepository.findByPhoneToken(piiToken)
                .or(() -> userRepository.findByEmailToken(piiToken))
                .orElseThrow(() -> new AuthException(ErrorCode.USER_NOT_FOUND,
                        "No account found"));

        // Verify OTP code
        otpService.verifyOtp(user, request.getOtpCode(), OtpPurpose.PASSWORD_RESET);

        // Generate secure password reset token
        String resetToken = generateSecureToken();
        String tokenHash = hashToken(resetToken);

        // Save reset token
        PasswordResetToken passwordResetToken = new PasswordResetToken();
        passwordResetToken.setUser(user);
        passwordResetToken.setTokenHash(tokenHash);
        passwordResetToken.setExpiresAt(LocalDateTime.now().plusMinutes(TOKEN_EXPIRY_MINUTES));
        passwordResetToken.setCreatedAt(LocalDateTime.now());
        passwordResetToken.setIpAddress(ipAddress);
        passwordResetToken.setUserAgent(userAgent);
        resetTokenRepository.save(passwordResetToken);

        // Audit log
        auditService.log(AuditEvent.PASSWORD_RESET_INITIATED, user.getId(), ipAddress, userAgent);

        log.info("Password reset initiated for user {}", user.getId());

        return new PasswordResetResponse(resetToken, TOKEN_EXPIRY_MINUTES);
    }

    @Transactional
    public void completePasswordReset(CompletePasswordResetRequest request) {
        // Hash the submitted token to lookup in database
        String tokenHash = hashToken(request.getToken());

        // Find reset token (only unused tokens)
        PasswordResetToken resetToken = resetTokenRepository.findByTokenHashAndUsedAtIsNull(tokenHash)
                .orElseThrow(() -> new AuthException(ErrorCode.TOKEN_INVALID,
                        "Invalid or expired reset token"));

        // Verify token is not expired
        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new AuthException(ErrorCode.TOKEN_EXPIRED,
                    "Reset token has expired. Please request a new password reset.");
        }

        // Update password
        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Mark token as used
        resetToken.setUsedAt(LocalDateTime.now());
        resetTokenRepository.save(resetToken);

        // Security: Invalidate all active sessions to force re-login with new password
        sessionManagementService.revokeAllSessions(user.getId());

        // Audit log
        auditService.log(AuditEvent.PASSWORD_RESET_COMPLETED, user.getId(), null, null);

        log.info("Password reset completed for user {}", user.getId());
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
