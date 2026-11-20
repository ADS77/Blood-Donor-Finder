package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.shared.exception.*;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.TokenType;
import com.bd.blooddonorfinder.payload.enums.LoginIdentifierType;
import com.bd.blooddonorfinder.payload.request.LoginRequest;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.ResendOtpRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.VerifyOtpRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.AuthResponse;
import com.bd.blooddonorfinder.modules.auth.application.dto.OtpSentResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.payload.response.TokenResponse;
import com.bd.blooddonorfinder.shared.security.CustomUserDetailsService;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.security.context.SondhanClientContext;
import com.bd.blooddonorfinder.shared.security.exception.InvalidJwtTokenException;
import com.bd.blooddonorfinder.shared.security.jwt.JwtTokenProvider;
import com.bd.blooddonorfinder.modules.auth.application.service.OtpService;
import com.bd.blooddonorfinder.modules.user.application.service.UserService;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpIssuanceService;
import com.bd.blooddonorfinder.shared.utils.LoginIdentifierResolver;
import com.bd.blooddonorfinder.shared.utils.Utils;
import com.bd.blooddonorfinder.shared.utils.constants.TokenErrorReason;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class SondhanAuthService implements AuthService {

    private static final String LOGIN_FAILED_METADATA =
            "{\"success\":false,\"reason\":\"INVALID_CREDENTIALS\"}";

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final CustomUserDetailsService userDetailsService;
    private final OtpService otpService;
    private final OtpIssuanceService otpIssuanceService;
    private final AuditService auditService;
    private final JwtTokenProvider tokenProvider;
    private final TokenStorageService tokenStorageService;
    private final AuthFailureRateLimiter authFailureRateLimiter;

    /**
     * A valid BCrypt hash used to keep the response time of "unknown user"
     * and "wrong password" paths comparable. The value is generated with the
     * configured encoder so the hashing cost always matches.
     */
    private final String dummyPasswordHash;

    public SondhanAuthService(UserService userService,
                              PasswordEncoder passwordEncoder,
                              CustomUserDetailsService userDetailsService,
                              OtpService otpService,
                              OtpIssuanceService otpIssuanceService,
                              AuditService auditService,
                              JwtTokenProvider tokenProvider,
                              TokenStorageService tokenStorageService,
                              AuthFailureRateLimiter authFailureRateLimiter) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.userDetailsService = userDetailsService;
        this.otpService = otpService;
        this.otpIssuanceService = otpIssuanceService;
        this.auditService = auditService;
        this.tokenProvider = tokenProvider;
        this.tokenStorageService = tokenStorageService;
        this.authFailureRateLimiter = authFailureRateLimiter;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-" + UUID.randomUUID());
    }

    @Override
    @Transactional(readOnly = true)
    public RestApiResponse<AuthResponse> login(LoginRequest loginRequest, SondhanClientContext clientContext) {
        String ipAddress = clientContext.getIpAddress();
        String subject = "unknown";
        boolean limitChecked = false;

        try {
            String identifier = normalizeIdentifier(loginRequest.getIdentifier());
            LoginIdentifierType identifierType = LoginIdentifierResolver.resolve(identifier);

            User user;
            try {
                user = userService.findByIdentifier(identifier, identifierType);
            } catch (AuthException | UserNotFoundException e) {
                // Unknown accounts share one per-IP bucket because there is no
                // user id to scope the counter to.
                authFailureRateLimiter.checkAllowed("login", ipAddress, subject);
                limitChecked = true;
                // Run a hash comparison anyway so that an attacker cannot reliably
                // distinguish "unknown account" from "wrong password" by timing.
                passwordEncoder.matches(loginRequest.getPassword(), dummyPasswordHash);
                log.warn("Login failed: no account for identifier type={}, ip={}",
                        identifierType, ipAddress);
                throw new BadCredentialsException("Invalid credentials");
            }

            subject = "user:" + user.getId();
            authFailureRateLimiter.checkAllowed("login", ipAddress, subject);
            limitChecked = true;

            if (!passwordEncoder.matches(loginRequest.getPassword(), user.getPassword())) {
                auditService.log(AuditEvent.LOGIN, user.getId(),
                        clientContext.getIpAddress(), clientContext.getUserAgent(), LOGIN_FAILED_METADATA);
                log.warn("Login failed: invalid password for userId={}, ip={}",
                        user.getId(), ipAddress);
                throw new BadCredentialsException("Invalid credentials");
            }

            validateLoginAllowed(user, clientContext);

            UserPrincipal principal = userDetailsService.buildPrincipal(user);
            TokenResponse tokenResponse;
            try {
                tokenResponse = tokenProvider.getTokenPair(principal);
            } catch (InvalidJwtTokenException e) {
                log.error("Failed to create token pair for userId: {}", user.getId(), e);
                throw new AuthenticationServiceException("Unable to complete authentication", e);
            }

            auditService.log(AuditEvent.LOGIN, principal.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(), "{\"success\":true}");
            log.info("Login successful for userId={}, ip={}", principal.getId(), clientContext.getIpAddress());

            AuthResponse authResponse = AuthResponse.builder()
                    .username(principal.getUsername())
                    .tokenResponse(tokenResponse)
                    .build();
            return RestApiResponse.success(authResponse, "Login successful");
        } catch (RuntimeException e) {
            if (!(e instanceof RateLimitExceededException)) {
                // Failures raised before the subject is resolved (for example a
                // malformed identifier) still consume the per-IP budget.
                if (!limitChecked) {
                    authFailureRateLimiter.checkAllowed("login", ipAddress, subject);
                }
                authFailureRateLimiter.recordFailure("login", ipAddress, subject);
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public RestApiResponse<OtpSentResponse> register(RegisterRequest registerRequest, SondhanClientContext clientContext) {
        OtpSentResponse otpSentResponse = userService.registerNewUser(
                registerRequest, clientContext.getIpAddress(), clientContext.getUserAgent());

        if (otpSentResponse == null) {
            throw new AuthException(ErrorCode.OTP_SEND_FAILED, "Failed to send OTP");
        }
        return Utils.buildSuccessRestResponse(HttpStatus.OK, otpSentResponse);
    }

    @Override
    public List<String> getUserRole(String token) {
        return tokenProvider.getRoles(parseToken(token));
    }

    @Override
    public User getUserDetails(String token) {
        UUID userId = tokenProvider.getUserId(parseToken(token));
        if (userId == null) {
            throw new AuthException(ErrorCode.TOKEN_INVALID, "Token does not contain a valid user id");
        }
        return userService.getUserWithRolePermissions(userId);
    }

    @Override
    public void logout(String accessToken, String refreshToken, SondhanClientContext clientContext) {
        UUID accessTokenUserId = revokeToken(accessToken);
        UUID refreshTokenUserId = revokeToken(refreshToken);
        UUID userId = accessTokenUserId != null ? accessTokenUserId : refreshTokenUserId;

        if (userId != null) {
            auditService.log(AuditEvent.LOGOUT, userId,
                    clientContext.getIpAddress(), clientContext.getUserAgent());
            log.info("Logout completed for userId={}", userId);
        } else {
            log.debug("Logout completed without a parsable access or refresh token");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TokenResponse refresh(String refreshTokenString, SondhanClientContext clientContext)
            throws InvalidJwtTokenException {

        if (!StringUtils.hasText(refreshTokenString)) {
            throw new InvalidJwtTokenException("Refresh token is required", TokenErrorReason.MISSING);
        }

        Claims claims = tokenProvider.parseAndValidateClaims(refreshTokenString);
        TokenType type;
        try {
            type = tokenProvider.getTokenType(claims);
        } catch (IllegalArgumentException e) {
            throw new InvalidJwtTokenException("Malformed refresh token", e, TokenErrorReason.MALFORMED);
        }
        if (type != TokenType.REFRESH_TOKEN) {
            throw new InvalidJwtTokenException("Expected refresh token", TokenErrorReason.WRONG_TYPE);
        }

        String jti = tokenProvider.getTokenId(claims);
        UUID userId = tokenProvider.getUserId(claims);
        if (!StringUtils.hasText(jti) || userId == null) {
            throw new InvalidJwtTokenException("Malformed refresh token", TokenErrorReason.MALFORMED);
        }

        if (!tokenStorageService.consumeRefreshToken(jti)) {
            // A validly signed refresh token that is no longer whitelisted means
            // it has already been rotated. Treat this as possible token theft.
            log.warn("Refresh token reuse detected for userId={}, jti={}", userId, jti);
            tokenStorageService.revokeAllTokensForUser(userId.toString());
            auditService.log(AuditEvent.REFRESH_REUSE_ATTACK, userId,
                    clientContext.getIpAddress(), clientContext.getUserAgent(),
                    "{\"jti\":\"" + jti + "\"}");
            throw new InvalidJwtTokenException("Refresh token has been revoked", TokenErrorReason.REVOKED);
        }

        User user;
        try {
            user = userService.getUserWithRolePermissions(userId);
        } catch (UserNotFoundException | AuthException e) {
            tokenStorageService.revokeAllTokensForUser(userId.toString());
            log.warn("Refresh rejected because user no longer exists: userId={}", userId);
            throw new InvalidJwtTokenException("User account no longer exists", TokenErrorReason.REVOKED);
        }

        if (!isAccountActive(user)) {
            tokenStorageService.revokeAllTokensForUser(userId.toString());
            log.warn("Refresh rejected because account is not active for userId={}", userId);
            throw new InvalidJwtTokenException("Account is not eligible for token refresh",
                    TokenErrorReason.REVOKED);
        }

        // The old refresh token was already consumed atomically above.
        UserPrincipal principal = userDetailsService.buildPrincipal(user);
        TokenResponse tokenResponse = tokenProvider.getTokenPair(principal);

        auditService.log(AuditEvent.REFRESH_TOKEN_ROTATED, userId,
                clientContext.getIpAddress(), clientContext.getUserAgent(),
                "{\"oldJti\":\"" + jti + "\"}");
        log.info("Rotated refresh token for userId={}", userId);
        return tokenResponse;
    }

    @Override
    @Transactional
    public RestApiResponse<AuthResponse> verifyOtp(SondhanClientContext clientContext, VerifyOtpRequest request) {
        String ipAddress = clientContext.getIpAddress();
        String subject = request.getUserId() != null ? request.getUserId().toString() : "unknown";
        String scope = "verify-otp:" + Utils.otpPurposeKey(request.getPurpose());
        authFailureRateLimiter.checkAllowed(scope, ipAddress, subject);

        try {
            OtpPurpose purpose = Utils.parseOtpPurpose(request.getPurpose());
            User user;
            try {
                user = userService.findById(request.getUserId());
            } catch (AuthException e) {
                // SECURITY: don't reveal whether a user_id exists — return the
                // same generic OTP error an unknown id would produce.
                log.warn("OTP verification for non-existent user_id={} from ip={}",
                        request.getUserId(), clientContext.getIpAddress());
                throw new OtpExpiredException(ErrorCode.OTP_EXPIRED,
                        OtpService.NO_ACTIVE_OTP_MESSAGE);
            }
            validateOtpPurpose(user, purpose);
            try {
                log.debug("Verifying otp for purpose : {}...", purpose);
                otpService.verifyOtp(user, request.getOtp(), purpose);
            } catch (InvalidOtpException | OtpExpiredException e) {
                log.warn("Failed to verify Otp for userId: {}, purpose: {}, cause: {}",
                        request.getUserId(), purpose, e.getMessage());
                auditService.log(AuditEvent.OTP_FAILED,
                        user.getId(),
                        clientContext.getIpAddress(),
                        clientContext.getUserAgent(),
                        "{\"purpose\":\"" + purpose + "\"}");
                throw e;
            } catch (OtpAlreadyUsedException e) {
                auditService.log(
                        AuditEvent.OTP_REUSE_ATTEMPT,
                        user.getId(),
                        clientContext.getIpAddress(),
                        clientContext.getUserAgent(),
                        "{\"purpose\":\"" + purpose + "\"}"
                );
                throw e;
            }

            completeOtpVerification(user, purpose);
            userService.saveUser(user);

            if (!purpose.isIssueAuthToken()) {
                log.debug("Otp verification successful, purpose : {}, no auth token issued", purpose);
                auditService.log(
                        AuditEvent.OTP_VERIFIED,
                        user.getId(),
                        clientContext.getIpAddress(),
                        clientContext.getUserAgent(),
                        "{\"purpose\":\"" + purpose + "\"}"
                );
                return RestApiResponse.success(AuthResponse.builder().build(), "OTP verified");
            }

            User reloadedUser = userService.getUserWithRolePermissions(user.getId());
            UserPrincipal principal = userDetailsService.buildPrincipal(reloadedUser);
            TokenResponse tokenResponse;
            try {
                tokenResponse = tokenProvider.getTokenPair(principal);
            } catch (InvalidJwtTokenException e) {
                log.error("Failed to create token pair for userId: {}...", user.getId(), e);
                throw new AuthenticationServiceException("Unable to complete authentication", e);
            }

            log.debug("......After successful otp verification for:{}, auth token created...", purpose);
            auditService.log(AuditEvent.OTP_VERIFIED,
                    principal.getId(),
                    clientContext.getIpAddress(),
                    clientContext.getUserAgent());

            AuthResponse authResponse = AuthResponse.builder()
                    .username(principal.getUsername())
                    .tokenResponse(tokenResponse)
                    .build();
            return RestApiResponse.success(authResponse, "OTP verified");
        } catch (RuntimeException e) {
            if (!(e instanceof RateLimitExceededException)) {
                authFailureRateLimiter.recordFailure(scope, ipAddress, subject);
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public RestApiResponse<OtpSentResponse> resendOtp(SondhanClientContext clientContext,
                                                      ResendOtpRequest request) {
        OtpPurpose purpose = Utils.parseOtpPurpose(request.getPurpose());
        // Non-throwing lookup: the throwing findById runs in this transaction and
        // would mark it rollback-only when caught, turning the decoy into a 500.
        User user = userService.findOptionalById(request.getUserId()).orElse(null);
        if (user == null) {
            // SECURITY: same decoy contract as verification — an unknown user_id
            // reads exactly like a real one ("OTP sent", nothing delivered), so
            // account existence cannot be probed through the resend endpoint.
            log.warn("OTP resend for non-existent user_id={} from ip={}",
                    request.getUserId(), clientContext.getIpAddress());
            return Utils.buildSuccessRestResponse(HttpStatus.OK,
                    new OtpSentResponse(request.getUserId(), "OTP sent", 180));
        }
        // Reuse the same purpose rules as verification so a resend cannot
        // bypass lockout, verification state or unsupported-purpose checks.
        validateOtpPurpose(user, purpose);

        int ttl = otpIssuanceService.issue(user, purpose);
        auditService.log(AuditEvent.OTP_SENT,
                user.getId(),
                clientContext.getIpAddress(),
                clientContext.getUserAgent(),
                "{\"purpose\":\"" + purpose + "\",\"resend\":true}");
        log.info("OTP resent to userId={}, purpose={}", user.getId(), purpose);

        return Utils.buildSuccessRestResponse(HttpStatus.OK,
                new OtpSentResponse(user.getId(), "OTP sent", ttl));
    }

    private String normalizeIdentifier(String identifier) {
        if (!StringUtils.hasText(identifier)) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return identifier.trim();
    }

    private void validateLoginAllowed(User user, SondhanClientContext clientContext) {
        if (user.isLocked()) {
            auditService.log(AuditEvent.ACCOUNT_LOCKED, user.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(),
                    "{\"reason\":\"LOGIN_ATTEMPT\"}");
            throw new AccountLockedException(ErrorCode.ACCOUNT_LOCKED,
                    "User account is locked. Try again after: " + user.getLockedUntil());
        }
        if (!Boolean.TRUE.equals(user.getIsVerified())) {
            auditService.log(AuditEvent.LOGIN, user.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(),
                    "{\"success\":false,\"reason\":\"USER_NOT_VERIFIED\"}");
            throw new UserNotVerifiedException(ErrorCode.USER_NOT_VERIFIED, "User is not verified");
        }
        if (!isAccountActive(user)) {
            auditService.log(AuditEvent.LOGIN, user.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(),
                    "{\"success\":false,\"reason\":\"ACCOUNT_DISABLED\"}");
            throw new AuthException(ErrorCode.UNAUTHORIZED, "Account is disabled");
        }
    }

    private boolean isAccountActive(User user) {
        return user.isEnabled() && user.isActive();
    }

    private UUID revokeToken(String tokenString) {
        if (!StringUtils.hasText(tokenString)) {
            return null;
        }
        try {
            Claims claims = tokenProvider.parseExpiredToken(tokenString);
            String jti = tokenProvider.getTokenId(claims);
            if (!StringUtils.hasText(jti)) {
                return null;
            }
            TokenType type = tokenProvider.getTokenType(claims);
            if (type == TokenType.ACCESS_TOKEN) {
                tokenStorageService.revokeAccessToken(jti);
            } else {
                tokenStorageService.revokeRefreshToken(jti);
            }
            return tokenProvider.getUserId(claims);
        } catch (InvalidJwtTokenException | IllegalArgumentException e) {
            log.debug("Could not revoke token — it is invalid or already expired: {}", e.getMessage());
            return null;
        }
    }

    private Claims parseToken(String token) {
        try {
            return tokenProvider.parseAndValidateClaims(token);
        } catch (InvalidJwtTokenException e) {
            throw new AuthException(ErrorCode.TOKEN_INVALID, e.getMessage());
        }
    }

    private void completeOtpVerification(User user, OtpPurpose purpose) {
        switch (purpose) {
            case REGISTER -> userService.completeRegistrationAfterOtpVerification(user);
            case LOGIN -> userService.completeLoginAfterOtpVerification(user);
            default -> throw new InvalidOtpPurposeException(
                    ErrorCode.UNSUPPORTED_OTP_PURPOSE, "Unsupported OTP purpose: " + purpose);
        }
    }

    private void validateOtpPurpose(User user, OtpPurpose purpose) {
        if (user.isLocked()) {
            throw new AccountLockedException(ErrorCode.ACCOUNT_LOCKED,
                    "User account is locked. Try again after: " + user.getLockedUntil());
        }
        switch (purpose) {
            case REGISTER -> validateRegistrationOtp(user);
            case LOGIN -> validateLoginOtp(user);
            default -> throw new InvalidOtpPurposeException(
                    ErrorCode.UNSUPPORTED_OTP_PURPOSE, "Unsupported OTP purpose: " + purpose);
        }
    }

    private void validateRegistrationOtp(User user) {
        if (Boolean.TRUE.equals(user.getIsVerified())) {
            throw new AuthException(ErrorCode.ALREADY_VERIFIED,
                    "User is already registered and verified");
        }
    }

    private void validateLoginOtp(User user) {
        if (user.isLocked()) {
            throw new AccountLockedException(ErrorCode.ACCOUNT_LOCKED,
                    "User account is locked. Try again after: " + user.getLockedUntil());
        }
        if (!Boolean.TRUE.equals(user.getIsVerified())) {
            throw new UserNotVerifiedException(ErrorCode.USER_NOT_VERIFIED, "User is not verified");
        }
        if (!isAccountActive(user)) {
            throw new AuthException(ErrorCode.UNAUTHORIZED, "Account is disabled");
        }
    }
}
