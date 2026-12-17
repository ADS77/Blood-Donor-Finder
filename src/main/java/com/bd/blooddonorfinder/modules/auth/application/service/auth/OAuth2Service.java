package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.user.application.service.SuspensionCheck;
import com.bd.blooddonorfinder.modules.auth.application.dto.AuthResponse;
import com.bd.blooddonorfinder.modules.auth.application.dto.GoogleLoginRequest;
import com.bd.blooddonorfinder.modules.auth.domain.model.DeviceType;
import com.bd.blooddonorfinder.modules.auth.domain.model.OAuth2Account;
import com.bd.blooddonorfinder.modules.auth.domain.model.OAuth2Provider;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.OAuth2AccountRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.response.TokenResponse;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.messaging.model.events.OAuth2LoginEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.SessionCreatedEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.security.CustomUserDetailsService;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.security.context.SondhanClientContext;
import com.bd.blooddonorfinder.shared.security.exception.InvalidJwtTokenException;
import com.bd.blooddonorfinder.shared.security.jwt.JwtTokenProvider;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiType;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class OAuth2Service {

    private final OAuth2AccountRepository oauth2AccountRepository;
    private final UserRepository userRepository;
    private final CustomUserDetailsService userDetailsService;
    private final JwtTokenProvider tokenProvider;
    private final SessionManagementService sessionManagementService;
    private final AuditService auditService;
    private final GenericKafkaEventProducer eventProducer;
    private final PiiTokenizer piiTokenizer;
    private final SuspensionCheck suspensionCheck;

    @Value("${oauth2.google.client-id}")
    private String googleClientId;

    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request, SondhanClientContext clientContext) {
        try {
            // Verify Google ID token
            GoogleIdToken.Payload payload = verifyGoogleToken(request.getIdToken());

            String providerUserId = payload.getSubject();
            String email = payload.getEmail();
            String name = (String) payload.get("name");
            String pictureUrl = (String) payload.get("picture");

            // Check if OAuth2 account already exists
            OAuth2Account oauth2Account = oauth2AccountRepository
                    .findByProviderAndProviderUserId(OAuth2Provider.GOOGLE, providerUserId)
                    .orElse(null);

            User user;
            boolean isNewUser = false;

            if (oauth2Account != null) {
                // Existing OAuth2 account - get linked user
                user = oauth2Account.getUser();

                // Update OAuth2 account info if changed
                boolean updated = false;
                if (!email.equals(oauth2Account.getEmail())) {
                    oauth2Account.setEmail(email);
                    updated = true;
                }
                if (!name.equals(oauth2Account.getDisplayName())) {
                    oauth2Account.setDisplayName(name);
                    updated = true;
                }
                if (!pictureUrl.equals(oauth2Account.getAvatarUrl())) {
                    oauth2Account.setAvatarUrl(pictureUrl);
                    updated = true;
                }
                if (updated) {
                    oauth2Account.setUpdatedAt(LocalDateTime.now());
                    oauth2AccountRepository.save(oauth2Account);
                }
            } else {
                // Create new user with Google account data
                PiiToken emailToken = piiTokenizer.findOrCreate(email, PiiType.EMAIL);

                User newUser = new User();
                String[] nameParts = name.split(" ", 2);
                newUser.setFirstName(nameParts[0]);
                newUser.setLastName(nameParts.length > 1 ? nameParts[1] : "");
                newUser.setEmailToken(emailToken);
                newUser.setPassword(UUID.randomUUID().toString()); // OAuth-only account, no password login
                newUser.setIsVerified(true); // Google account is verified
                newUser.setActive(true);
                newUser.setIsAvailable(false); // Not available until profile is complete (phone + blood group)
                newUser = userRepository.save(newUser);

                // Link OAuth2 account to new user
                oauth2Account = new OAuth2Account();
                oauth2Account.setUser(newUser);
                oauth2Account.setProvider(OAuth2Provider.GOOGLE);
                oauth2Account.setProviderUserId(providerUserId);
                oauth2Account.setEmail(email);
                oauth2Account.setDisplayName(name);
                oauth2Account.setAvatarUrl(pictureUrl);
                oauth2AccountRepository.save(oauth2Account);

                isNewUser = true;
                user = newUser;

                log.info("Created new user via OAuth2: userId={}, provider=GOOGLE, email={}",
                        newUser.getId(), email);
            }

            suspensionCheck.requireNotSuspended(user);

            // Generate JWT tokens
            UserPrincipal principal = userDetailsService.buildPrincipal(user);
            TokenResponse tokenResponse = tokenProvider.getTokenPair(principal);

            // Create session
            DeviceType deviceType = parseDeviceType(request.getDeviceType());
            LocalDateTime tokenExpiry = LocalDateTime.now().plusSeconds(tokenResponse.getExpiresIn());
            String jti = extractJtiFromToken(tokenResponse.getAccessToken());

            sessionManagementService.createSession(
                    user.getId(),
                    jti,
                    request.getDeviceName(),
                    deviceType,
                    clientContext.getIpAddress(),
                    clientContext.getUserAgent(),
                    tokenExpiry
            );

            // Publish OAuth2 login event
            try {
                OAuth2LoginEvent loginEvent = OAuth2LoginEvent.of(
                        user.getId(),
                        OAuth2Provider.GOOGLE.name(),
                        providerUserId,
                        email,
                        clientContext.getIpAddress(),
                        clientContext.getUserAgent(),
                        isNewUser
                );
                eventProducer.publishEvent(loginEvent);
            } catch (Exception e) {
                log.error("Failed to publish OAuth2LoginEvent for userId: {}", user.getId(), e);
            }

            // Audit log
            String metadata = String.format("{\"provider\":\"GOOGLE\",\"is_new_user\":%b}", isNewUser);
            auditService.log(AuditEvent.LOGIN, user.getId(),
                    clientContext.getIpAddress(), clientContext.getUserAgent(), metadata);

            log.info("OAuth2 login successful: userId={}, provider=GOOGLE, ip={}",
                    user.getId(), clientContext.getIpAddress());

            return AuthResponse.builder()
                    .username(email) // Use email from Google token payload
                    .tokenResponse(tokenResponse)
                    .build();

        } catch (GeneralSecurityException | IOException e) {
            log.error("Failed to verify Google ID token", e);
            throw new AuthException(ErrorCode.TOKEN_INVALID, "Invalid Google ID token");
        } catch (InvalidJwtTokenException e) {
            log.error("Failed to generate JWT token pair", e);
            throw new AuthException(ErrorCode.AUTH_FAILED, "Failed to complete authentication");
        }
    }

    private GoogleIdToken.Payload verifyGoogleToken(String idTokenString)
            throws GeneralSecurityException, IOException {
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(),
                GsonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList(googleClientId))
                .build();

        GoogleIdToken idToken = verifier.verify(idTokenString);
        if (idToken == null) {
            throw new AuthException(ErrorCode.TOKEN_INVALID, "Invalid Google ID token");
        }

        return idToken.getPayload();
    }

    private DeviceType parseDeviceType(String deviceTypeStr) {
        if (deviceTypeStr == null) {
            return DeviceType.UNKNOWN;
        }
        try {
            return DeviceType.valueOf(deviceTypeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            return DeviceType.UNKNOWN;
        }
    }

    private String extractJtiFromToken(String accessToken) {
        try {
            return tokenProvider.getJtiFromToken(accessToken);
        } catch (Exception e) {
            log.warn("Failed to extract JTI from token, using random UUID", e);
            return UUID.randomUUID().toString();
        }
    }
}
