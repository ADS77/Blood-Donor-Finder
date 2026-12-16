package com.bd.blooddonorfinder.service.auth;

import com.bd.blooddonorfinder.modules.auth.application.dto.CompletePasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.ForgotPasswordRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.PasswordResetRequest;
import com.bd.blooddonorfinder.modules.auth.application.service.OtpService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.AuthFailureRateLimiter;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PasswordResetService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.SessionManagementService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpIssuanceService;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.PasswordResetToken;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.PasswordResetTokenRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AccountLockedException;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.OtpExpiredException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordResetServiceTest {

    private static final String EMAIL = "rahim@example.com";

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordResetTokenRepository resetTokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PiiTokenizer piiTokenizer;
    @Mock
    private OtpService otpService;
    @Mock
    private OtpIssuanceService otpIssuanceService;
    @Mock
    private AuthFailureRateLimiter authFailureRateLimiter;
    @Mock
    private SessionManagementService sessionManagementService;
    @Mock
    private TokenStorageService tokenStorageService;
    @Mock
    private AuditService auditService;
    @InjectMocks
    private PasswordResetService service;

    private final User user = new User();

    @BeforeEach
    void setUp() {
        user.setId(UUID.randomUUID());
        user.setActive(true);
        PiiToken token = mock(PiiToken.class);
        when(piiTokenizer.findByPlaintext(anyString())).thenReturn(Optional.empty());
        when(piiTokenizer.findByPlaintext(EMAIL)).thenReturn(Optional.of(token));
        when(userRepository.findByEmailToken(token)).thenReturn(Optional.of(user));
    }

    @Test
    void requestCode_sendsACodeAndAnswersTheSameForUnknownAccounts() {
        var known = service.requestCode(forgot(EMAIL), "ip", "agent");
        var unknown = service.requestCode(forgot("nobody@example.com"), "ip", "agent");

        verify(otpIssuanceService).issue(user, OtpPurpose.PASSWORD_RESET);
        assertEquals(known, unknown);
    }

    @Test
    void requestCode_doesNotRevealThatSendingFailed() {
        when(otpIssuanceService.issue(user, OtpPurpose.PASSWORD_RESET))
                .thenThrow(new AuthException(ErrorCode.RATE_LIMITED, "Too many"));

        assertNotNull(service.requestCode(forgot(EMAIL), "ip", "agent"));
    }

    @Test
    void initiate_unknownAccountReadsLikeAMissingCode() {
        assertThrows(OtpExpiredException.class,
                () -> service.initiatePasswordReset(reset("nobody@example.com"), "ip", "agent"));
        verify(authFailureRateLimiter).recordFailure("password-reset", "ip", "unknown");
    }

    @Test
    void initiate_isRefusedWhileTheAccountIsLocked() {
        user.lockUntil(Instant.now().plusSeconds(60));

        assertThrows(AccountLockedException.class, () -> service.initiatePasswordReset(reset(EMAIL), "ip", "agent"));
        verifyNoInteractions(otpService);
    }

    @Test
    void complete_changesThePasswordAndSignsEveryoneOut() {
        PasswordResetToken token = resetToken(LocalDateTime.now().plusMinutes(5));
        when(passwordEncoder.encode("New#Pass123")).thenReturn("hash");

        service.completePasswordReset(complete());

        assertEquals("hash", user.getPassword());
        assertTrue(token.isUsed());
        verify(tokenStorageService).revokeAllTokensForUser(user.getId().toString());
    }

    @Test
    void complete_refusesAnExpiredReset() {
        resetToken(LocalDateTime.now().minusMinutes(1));

        assertThrows(AuthException.class, () -> service.completePasswordReset(complete()));
        verify(userRepository, never()).save(any());
    }

    private PasswordResetToken resetToken(LocalDateTime expiresAt) {
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(user);
        token.setExpiresAt(expiresAt);
        when(resetTokenRepository.findByTokenHashAndUsedAtIsNull(anyString())).thenReturn(Optional.of(token));
        return token;
    }

    private static ForgotPasswordRequest forgot(String identifier) {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setIdentifier(identifier);
        return request;
    }

    private static PasswordResetRequest reset(String identifier) {
        PasswordResetRequest request = new PasswordResetRequest();
        request.setIdentifier(identifier);
        request.setOtpCode("111111");
        return request;
    }

    private static CompletePasswordResetRequest complete() {
        CompletePasswordResetRequest request = new CompletePasswordResetRequest();
        request.setToken("token");
        request.setNewPassword("New#Pass123");
        return request;
    }
}
