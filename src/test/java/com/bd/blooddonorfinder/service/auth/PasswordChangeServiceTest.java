package com.bd.blooddonorfinder.service.auth;

import com.bd.blooddonorfinder.modules.auth.application.dto.ChangePasswordRequest;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.AuthFailureRateLimiter;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PasswordChangeService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.SessionManagementService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.response.TokenResponse;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.security.CustomUserDetailsService;
import com.bd.blooddonorfinder.shared.security.context.SondhanClientContext;
import com.bd.blooddonorfinder.shared.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordChangeServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthFailureRateLimiter authFailureRateLimiter;
    @Mock
    private SessionManagementService sessionManagementService;
    @Mock
    private TokenStorageService tokenStorageService;
    @Mock
    private CustomUserDetailsService userDetailsService;
    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private AuditService auditService;
    @InjectMocks
    private PasswordChangeService service;

    private final UUID userId = UUID.randomUUID();
    private final User user = new User("Rahim", "Uddin", null);
    private final SondhanClientContext client = SondhanClientContext.builder().ipAddress("ip").build();

    @BeforeEach
    void setUp() {
        user.setId(userId);
        user.setPassword("old-hash");
        when(userRepository.findUserWithRolesAndPermissionsById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("new")).thenReturn("new-hash");
    }

    @Test
    void change_savesBeforeItReplacesEveryToken() {
        TokenResponse tokens = mock(TokenResponse.class);
        when(tokenProvider.getTokenPair(any())).thenReturn(tokens);

        assertSame(tokens, service.change(userId, request("old", "new"), client));

        assertEquals("new-hash", user.getPassword());
        InOrder order = inOrder(userRepository, tokenStorageService, tokenProvider);
        order.verify(userRepository).save(user);
        order.verify(tokenStorageService).revokeAllTokensForUser(userId.toString());
        order.verify(tokenProvider).getTokenPair(any());
    }

    @Test
    void change_countsWrongCurrentPasswords() {
        AuthException error = assertThrows(AuthException.class,
                () -> service.change(userId, request("wrong", "new"), client));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verify(authFailureRateLimiter).recordFailure(any(), eq("ip"), eq(userId.toString()));
        verify(userRepository, never()).save(any());
        verifyNoInteractions(tokenStorageService);
    }

    @Test
    void change_refusesTheSamePassword() {
        assertThrows(AuthException.class, () -> service.change(userId, request("old", "old"), client));
        verify(userRepository, never()).save(any());
    }

    private static ChangePasswordRequest request(String current, String next) {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword(current);
        request.setNewPassword(next);
        return request;
    }
}
