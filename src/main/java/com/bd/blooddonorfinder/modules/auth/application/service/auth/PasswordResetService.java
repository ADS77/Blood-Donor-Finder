package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.auth.application.dto.CompletePasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetResponse;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpCode;
import com.bd.blooddonorfinder.modules.auth.domain.model.PasswordResetToken;
import com.bd.blooddonorfinder.modules.auth.domain.repository.OtpCodeRepository;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.PasswordResetTokenRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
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

    private static final int TOKEN_EXPIRY_MINUTES = 30;
    private static final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public PasswordResetResponse initiatePasswordReset(PasswordResetRequest request, String ipAddress, String userAgent) {
        // TODO: Implement user lookup with PII token system
        // For now, this is a placeholder implementation
        throw new AuthException(ErrorCode.INVALID_REQUEST,
                "Password reset with OTP not fully implemented yet. Please use the standard password reset flow.");
    }

    @Transactional
    public void completePasswordReset(CompletePasswordResetRequest request) {
        // TODO: Implement full password reset completion
        throw new AuthException(ErrorCode.INVALID_REQUEST,
                "Password reset completion not fully implemented yet.");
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
