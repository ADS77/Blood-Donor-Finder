package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.auth.application.dto.ChangePasswordRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.response.TokenResponse;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.security.CustomUserDetailsService;
import com.bd.blooddonorfinder.shared.security.context.SondhanClientContext;
import com.bd.blooddonorfinder.shared.security.jwt.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Changes the password of someone who is signed in. Every device is signed
 * out, and the one that made the change gets new tokens.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PasswordChangeService {

    private static final String SCOPE = "password-change";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthFailureRateLimiter authFailureRateLimiter;
    private final SessionManagementService sessionManagementService;
    private final TokenStorageService tokenStorageService;
    private final CustomUserDetailsService userDetailsService;
    private final JwtTokenProvider tokenProvider;
    private final AuditService auditService;

    /** Not transactional: the password must be saved before the old tokens are replaced. */
    public TokenResponse change(UUID userId, ChangePasswordRequest request, SondhanClientContext client) {
        User user = userRepository.findUserWithRolesAndPermissionsById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        requireCurrentPassword(user, request.getCurrentPassword(), client.getIpAddress());
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "Choose a password you are not using already");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        sessionManagementService.revokeAllSessions(userId);
        tokenStorageService.revokeAllTokensForUser(userId.toString());
        auditService.log(AuditEvent.PASSWORD_RESET_COMPLETED, userId,
                client.getIpAddress(), client.getUserAgent(), "{\"method\":\"CHANGE\"}");
        log.info("Password changed for user {}", userId);
        return tokenProvider.getTokenPair(userDetailsService.buildPrincipal(user));
    }

    /** Limited, so that a stolen token cannot be used to guess the password. */
    private void requireCurrentPassword(User user, String currentPassword, String ipAddress) {
        String subject = user.getId().toString();
        authFailureRateLimiter.checkAllowed(SCOPE, ipAddress, subject);
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            authFailureRateLimiter.recordFailure(SCOPE, ipAddress, subject);
            throw new AuthException(ErrorCode.INVALID_REQUEST, "Your current password is not correct");
        }
    }
}
