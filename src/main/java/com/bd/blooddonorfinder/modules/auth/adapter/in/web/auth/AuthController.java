package com.bd.blooddonorfinder.modules.auth.adapter.in.web.auth;

import com.bd.blooddonorfinder.payload.request.LoginRequest;
import com.bd.blooddonorfinder.payload.request.RefreshTokenRequest;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.modules.auth.application.dto.*;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.payload.response.TokenResponse;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.security.context.SondhanClientContext;
import com.bd.blooddonorfinder.shared.security.exception.InvalidJwtTokenException;
import com.bd.blooddonorfinder.shared.security.jwt.JwtTokenProvider;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.AuthService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.OAuth2Service;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PasswordChangeService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PasswordResetService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.SessionManagementService;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Login, register, OTP, token refresh, and logout")
@Slf4j
public class AuthController {

    private final AuthService authService;
    private final JwtTokenProvider tokenProvider;
    private final OAuth2Service oauth2Service;
    private final PasswordResetService passwordResetService;
    private final SessionManagementService sessionManagementService;
    private final PasswordChangeService passwordChangeService;

    public AuthController(AuthService authService,
                         JwtTokenProvider tokenProvider,
                         OAuth2Service oauth2Service,
                         PasswordResetService passwordResetService,
                         SessionManagementService sessionManagementService,
                         PasswordChangeService passwordChangeService) {
        this.authService = authService;
        this.tokenProvider = tokenProvider;
        this.oauth2Service = oauth2Service;
        this.passwordResetService = passwordResetService;
        this.sessionManagementService = sessionManagementService;
        this.passwordChangeService = passwordChangeService;
    }

    @PostMapping("/login")
    @Operation(summary = "Login", description = "Authenticate with email/phone and password, receive JWT token pair")
    public ResponseEntity<RestApiResponse<TokenResponse>> login(
            @Valid @RequestBody LoginRequest loginRequest,
            HttpServletRequest httpRequest) {
        log.info("Login attempt received");
        SondhanClientContext clientContext = Utils.buildClientContext(httpRequest);
        try {
            AuthResponse authResponse = authService.login(loginRequest, clientContext).getSuccess().getData();
            RestApiResponse<TokenResponse> apiResponse = Utils.buildSuccessRestResponse(
                    HttpStatus.OK, authResponse.getTokenResponse());
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        } catch (UsernameNotFoundException | BadCredentialsException e) {
            RestApiResponse<TokenResponse> apiResponse = Utils.buildErrorRestResponse(
                    HttpStatus.UNAUTHORIZED, "login", "Invalid username or password");
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        }
    }

    @PostMapping("/register")
    @Operation(summary = "Register user", description = "Register user with UserRegistrationRequest")
    public ResponseEntity<RestApiResponse<OtpSentResponse>> registerUser(
            @Valid @RequestBody RegisterRequest registerRequest,
            HttpServletRequest httpRequest) {

        log.debug("Registering {} {}", registerRequest.getFirstName(), registerRequest.getLastName());
        SondhanClientContext clientContext = Utils.buildClientContext(httpRequest);
        RestApiResponse<OtpSentResponse> response = authService.register(registerRequest, clientContext);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh tokens", description = "Exchange a valid refresh token for a new token pair")
    public ResponseEntity<RestApiResponse<TokenResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            HttpServletRequest httpRequest) {

        SondhanClientContext clientContext = Utils.buildClientContext(httpRequest);
        RestApiResponse<TokenResponse> apiResponse;
        try {
            TokenResponse tokens = authService.refresh(request.getRefreshToken(), clientContext);
            apiResponse = Utils.buildSuccessRestResponse(HttpStatus.OK, tokens);
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);

        } catch (InvalidJwtTokenException e) {
            log.warn("Token refresh failed: {} (reason={})", e.getMessage(), e.getReason());
            String message = switch (e.getReason()) {
                case EXPIRED -> "Refresh token has expired — please login again";
                case REVOKED -> "Refresh token has been revoked — please login again";
                case WRONG_TYPE -> "Invalid token type, expected a refresh token";
                case SIGNATURE_INVALID -> "Refresh token signature verification failed";
                case MISSING -> "Refresh token is required";
                default -> "Invalid refresh token";
            };
            apiResponse = Utils.buildErrorRestResponse(HttpStatus.UNAUTHORIZED, "refresh", message);
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);

        } catch (UsernameNotFoundException e) {
            apiResponse = Utils.buildErrorRestResponse(
                    HttpStatus.UNAUTHORIZED, "refresh", "User account no longer exists");
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        }
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout", description = "Revoke access and refresh tokens")
    public ResponseEntity<Map<String, String>> logout(
            HttpServletRequest request,
            @RequestBody(required = false) RefreshTokenRequest body) {

        String accessToken = tokenProvider.resolveToken(request);
        String refreshToken = body != null ? body.getRefreshToken() : null;
        SondhanClientContext clientContext = Utils.buildClientContext(request);

        authService.logout(accessToken, refreshToken, clientContext);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PostMapping("/verify-otp")
    @Operation(summary = "Verify OTP", description = "Verify OTP for registration or 2FA login")
    public ResponseEntity<RestApiResponse<AuthResponse>> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest verifyOtpRequest,
            HttpServletRequest httpServletRequest) {

        log.debug("Verifying otp for userId: {}, purpose: {}",
                verifyOtpRequest.getUserId(), verifyOtpRequest.getPurpose());
        SondhanClientContext clientContext = Utils.buildClientContext(httpServletRequest);
        RestApiResponse<AuthResponse> response = authService.verifyOtp(clientContext, verifyOtpRequest);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @PostMapping("/resend-otp")
    @Operation(summary = "Resend OTP", description = "Generate and send a new OTP for registration or login")
    public ResponseEntity<RestApiResponse<OtpSentResponse>> resendOtp(
            @Valid @RequestBody ResendOtpRequest resendOtpRequest,
            HttpServletRequest httpServletRequest) {

        log.debug("Resending otp for userId: {}, purpose: {}",
                resendOtpRequest.getUserId(), resendOtpRequest.getPurpose());
        SondhanClientContext clientContext = Utils.buildClientContext(httpServletRequest);
        RestApiResponse<OtpSentResponse> response = authService.resendOtp(clientContext, resendOtpRequest);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @PostMapping("/oauth/google")
    @Operation(summary = "Google OAuth2 login", description = "Authenticate with Google ID token")
    public ResponseEntity<RestApiResponse<TokenResponse>> googleLogin(
            @Valid @RequestBody GoogleLoginRequest request,
            HttpServletRequest httpRequest) {

        log.info("Google OAuth2 login attempt");
        SondhanClientContext clientContext = Utils.buildClientContext(httpRequest);

        try {
            AuthResponse authResponse = oauth2Service.loginWithGoogle(request, clientContext);
            RestApiResponse<TokenResponse> apiResponse = Utils.buildSuccessRestResponse(
                    HttpStatus.OK, authResponse.getTokenResponse());
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        } catch (AuthException e) {
            log.warn("Google login failed: {}", e.getMessage());
            RestApiResponse<TokenResponse> apiResponse = Utils.buildErrorRestResponse(
                    HttpStatus.UNAUTHORIZED, "google-login", e.getMessage());
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        }
    }

    @PostMapping("/password/forgot")
    @Operation(summary = "Request a password reset code", description = "Same answer whether or not the account exists")
    public ResponseEntity<RestApiResponse<OtpSentResponse>> requestPasswordResetCode(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {

        SondhanClientContext clientContext = Utils.buildClientContext(httpRequest);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, passwordResetService.requestCode(
                request, clientContext.getIpAddress(), clientContext.getUserAgent())));
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Initiate password reset", description = "Exchange the emailed code for a reset token")
    public ResponseEntity<RestApiResponse<PasswordResetResponse>> initiatePasswordReset(
            @Valid @RequestBody PasswordResetRequest request,
            HttpServletRequest httpRequest) {

        SondhanClientContext clientContext = Utils.buildClientContext(httpRequest);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                passwordResetService.initiatePasswordReset(
                        request, clientContext.getIpAddress(), clientContext.getUserAgent())));
    }

    @PostMapping("/password/reset/complete")
    @Operation(summary = "Complete password reset", description = "Reset password with valid token")
    public ResponseEntity<Map<String, String>> completePasswordReset(
            @Valid @RequestBody CompletePasswordResetRequest request) {

        passwordResetService.completePasswordReset(request);
        return ResponseEntity.ok(Map.of("message", "Password reset successfully"));
    }

    @PostMapping("/password/change")
    @Operation(summary = "Change password", description = "Signs out every device and returns new tokens for this one")
    public ResponseEntity<RestApiResponse<TokenResponse>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletRequest httpRequest) {

        TokenResponse tokens = passwordChangeService.change(
                principal.getId(), request, Utils.buildClientContext(httpRequest));
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, tokens));
    }

    @GetMapping("/sessions")
    @Operation(summary = "List active sessions", description = "Get all active sessions for the authenticated user")
    public ResponseEntity<RestApiResponse<List<SessionDto>>> getActiveSessions(
            @AuthenticationPrincipal UserPrincipal principal) {

        log.debug("Fetching active sessions for user: {}", principal.getId());

        try {
            List<SessionDto> sessions = sessionManagementService.getActiveSessions(principal.getId());
            RestApiResponse<List<SessionDto>> apiResponse = Utils.buildSuccessRestResponse(
                    HttpStatus.OK, sessions);
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        } catch (Exception e) {
            log.error("Error fetching sessions", e);
            RestApiResponse<List<SessionDto>> apiResponse = Utils.buildErrorRestResponse(
                    HttpStatus.INTERNAL_SERVER_ERROR, "sessions", "Failed to fetch sessions");
            return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
        }
    }

    @DeleteMapping("/sessions/{sessionId}")
    @Operation(summary = "Revoke session", description = "Revoke a specific session")
    public ResponseEntity<Map<String, String>> revokeSession(
            @PathVariable UUID sessionId,
            @AuthenticationPrincipal UserPrincipal principal) {

        log.info("Revoking session {} for user {}", sessionId, principal.getId());

        try {
            sessionManagementService.revokeSession(principal.getId(), sessionId);
            return ResponseEntity.ok(Map.of("message", "Session revoked successfully"));
        } catch (Exception e) {
            log.error("Error revoking session", e);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Failed to revoke session"));
        }
    }
}
