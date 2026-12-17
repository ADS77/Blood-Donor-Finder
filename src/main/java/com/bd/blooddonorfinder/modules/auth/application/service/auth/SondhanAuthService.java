package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.user.application.service.SuspensionCheck;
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
import com.bd.blooddonorfinder.modules.user.application.service.RegistrationService;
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
    private final RegistrationService registrationService;
    private final SuspensionCheck suspensionCheck;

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
                              AuthFailureRateLimiter authFailureRateLimiter,
                              RegistrationService registrationService,
                              SuspensionCheck suspensionCheck) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.userDetailsService = userDetailsService;
        this.otpService = otpService;
        this.otpIssuanceService = otpIssuanceService;
        this.auditService = auditService;
        this.tokenProvider = tokenProvider;
        this.tokenStorageService = tokenStorageService;
        this.authFailureRateLimiter = authFailureRateLimiter;
        this.registrationService = registrationService;
        this.suspensionCheck = suspensionCheck;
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

            AuthResponse authResponse = signIn(user);
            auditService.log(AuditEvent.LOGIN, user.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(), "{\"success\":true}");
            log.info("Login successful for userId={}, ip={}", user.getId(), clientContext.getIpAddress());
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
        OtpSentResponse otpSentResponse = registrationService.register(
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
            requireRegistrationPurpose(purpose);
            User user = findAccountToConfirm(request.getUserId(), ipAddress);
            validateRegistrationOtp(user);
            checkCode(user, request.getOtp(), purpose, clientContext);

            userService.completeRegistrationAfterOtpVerification(user);
            userService.saveUser(user);

            AuthResponse authResponse = signIn(userService.getUserWithRolePermissions(user.getId()));
            auditService.log(AuditEvent.OTP_VERIFIED, user.getId(), ipAddress, clientContext.getUserAgent());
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
        // Checked before the lookup, so the answer is the same for unknown users
        requireRegistrationPurpose(purpose);
        // Non-throwing lookup: the throwing findById runs in this transaction and
        // would mark it rollback-only when caught, turning the decoy into a 500.
        User user = userService.findOptionalById(request.getUserId())
                .filter(User::isEnabled) // replaced by a newer registration
                .orElse(null);
        if (user == null) {
            // SECURITY: same decoy contract as verification — an unknown user_id
            // reads exactly like a real one ("OTP sent", nothing delivered), so
            // account existence cannot be probed through the resend endpoint.
            log.warn("OTP resend for non-existent user_id={} from ip={}",
                    request.getUserId(), clientContext.getIpAddress());
            return Utils.buildSuccessRestResponse(HttpStatus.OK,
                    new OtpSentResponse(request.getUserId(), "OTP sent", 180));
        }
        // Same rules as verification, so a resend cannot bypass lockout or verification state
        validateRegistrationOtp(user);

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

    /** An unknown id gets the same answer as an expired code, so ids cannot be probed. */
    private User findAccountToConfirm(UUID userId, String ipAddress) {
        try {
            return userService.findById(userId);
        } catch (AuthException e) {
            log.warn("OTP verification for non-existent user_id={} from ip={}", userId, ipAddress);
            throw new OtpExpiredException(ErrorCode.OTP_EXPIRED, OtpService.NO_ACTIVE_OTP_MESSAGE);
        }
    }

    /** Checks the code; a wrong, expired or reused one is written to the audit log. */
    private void checkCode(User user, String code, OtpPurpose purpose, SondhanClientContext clientContext) {
        try {
            otpService.verifyOtp(user, code, purpose);
        } catch (InvalidOtpException | OtpExpiredException e) {
            log.warn("Failed to verify Otp for userId: {}, purpose: {}, cause: {}",
                    user.getId(), purpose, e.getMessage());
            auditRejectedCode(AuditEvent.OTP_FAILED, user, purpose, clientContext);
            throw e;
        } catch (OtpAlreadyUsedException e) {
            auditRejectedCode(AuditEvent.OTP_REUSE_ATTEMPT, user, purpose, clientContext);
            throw e;
        }
    }

    private void auditRejectedCode(AuditEvent event, User user, OtpPurpose purpose,
                                   SondhanClientContext clientContext) {
        auditService.log(event, user.getId(), clientContext.getIpAddress(), clientContext.getUserAgent(),
                "{\"purpose\":\"" + purpose + "\"}");
    }

    /** Issues the tokens for an account that has already proven who it is. */
    private AuthResponse signIn(User user) {
        UserPrincipal principal = userDetailsService.buildPrincipal(user);
        try {
            return AuthResponse.builder()
                    .username(principal.getUsername())
                    .tokenResponse(tokenProvider.getTokenPair(principal))
                    .build();
        } catch (InvalidJwtTokenException e) {
            log.error("Failed to create token pair for userId: {}", user.getId(), e);
            throw new AuthenticationServiceException("Unable to complete authentication", e);
        }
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
            throw new UserNotVerifiedException(user.getId(), "User is not verified");
        }
        suspensionCheck.requireNotSuspended(user);
        if (!isAccountActive(user)) {
            auditService.log(AuditEvent.LOGIN, user.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(),
                    "{\"success\":false,\"reason\":\"ACCOUNT_DISABLED\"}");
            throw new AuthException(ErrorCode.UNAUTHORIZED, "Account is disabled");
        }
    }

    private boolean isAccountActive(User user) {
        return user.isEnabled() && user.isActive() && !user.isSuspended();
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

    /**
     * Only registration may be confirmed by a code alone. User ids are visible
     * to other users, so a LOGIN code would let anyone sign in to an account
     * without its password.
     */
    private static void requireRegistrationPurpose(OtpPurpose purpose) {
        if (purpose != OtpPurpose.REGISTER) {
            throw new InvalidOtpPurposeException(
                    ErrorCode.UNSUPPORTED_OTP_PURPOSE, "Unsupported OTP purpose: " + purpose);
        }
    }

    private void validateRegistrationOtp(User user) {
        if (user.isLocked()) {
            throw new AccountLockedException(ErrorCode.ACCOUNT_LOCKED,
                    "User account is locked. Try again after: " + user.getLockedUntil());
        }
        if (Boolean.TRUE.equals(user.getIsVerified())) {
            throw new AuthException(ErrorCode.ALREADY_VERIFIED,
                    "User is already registered and verified");
        }
    }
}
