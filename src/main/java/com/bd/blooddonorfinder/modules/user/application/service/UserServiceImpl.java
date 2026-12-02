package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.shared.security.Role;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiType;
import com.bd.blooddonorfinder.payload.enums.LoginIdentifierType;
import com.bd.blooddonorfinder.payload.response.*;
import com.bd.blooddonorfinder.modules.user.application.dto.UserProfileDto;
import com.bd.blooddonorfinder.modules.auth.application.dto.OtpSentResponse;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.RoleRepository;
import com.bd.blooddonorfinder.modules.geosearch.application.service.GeoLocationService;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpIssuanceService;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import com.bd.blooddonorfinder.shared.utils.Utils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class UserServiceImpl implements UserService{
    private final UserRepository userRepository;
    private final GenericKafkaEventProducer eventProducer;
    private final PasswordEncoder passwordEncoder;
    private final GeoLocationService geoLocationService;
    private final PiiTokenizer piiTokenizer;
    private final RoleRepository roleRepository;
    private final OtpIssuanceService otpIssuanceService;
    private final AuditService auditService;

    public UserServiceImpl(UserRepository userRepository,
                           GenericKafkaEventProducer eventProducer,
                           PasswordEncoder passwordEncoder,
                           GeoLocationService geoLocationService,
                           PiiTokenizer piiTokenizer,
                           RoleRepository roleRepository,
                           OtpIssuanceService otpIssuanceService,
                           AuditService auditService) {
        this.userRepository = userRepository;
        this.eventProducer = eventProducer;
        this.passwordEncoder = passwordEncoder;
        this.geoLocationService = geoLocationService;
        this.piiTokenizer = piiTokenizer;
        this.roleRepository = roleRepository;
        this.otpIssuanceService = otpIssuanceService;
        this.auditService = auditService;
    }

    private final String ROLE_DEFAULT = AppPermissions.ROLE_DONOR;

    @Override
    @Transactional
    public User findById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new AuthException(ErrorCode.USER_NOT_FOUND, "User not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> findOptionalById(UUID userId) {
        return userRepository.findById(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileDto getProfile(UUID userId) {
        User user = userRepository.findUserWithRolesAndPermissionsById(userId)
                .orElseThrow(() -> new AuthException(ErrorCode.USER_NOT_FOUND, "User not found"));
        return UserProfileDto.from(user, decryptEmail(user), decryptPhone(user));
    }

    @Override
    @Transactional(readOnly = true)
    public DonorDetailDto getDonorDetail(UUID donorId) {
        // Only active accounts holding the donor role are donors. Unknown,
        // unverified and admin-only accounts all read the same 404 so the
        // endpoint cannot be used to probe account state.
        User donor = userRepository.findUserWithRolesAndPermissionsById(donorId)
                .filter(User::isActive)
                .filter(user -> user.getRoles() != null && user.getRoles().stream()
                        .anyMatch(role -> AppPermissions.ROLE_DONOR.equals(role.getName())))
                .orElseThrow(() -> new UserNotFoundException("Donor not found"));
        return DonorDetailDto.from(donor);
    }

    private String decryptEmail(User user) {
        return decrypt(user.getEmailToken(), "email", user.getId());
    }

    private String decryptPhone(User user) {
        return decrypt(user.getPhoneToken(), "phone", user.getId());
    }

    /**
     * PII decryption is best-effort for reads: a rotated or missing key must
     * not make the caller's own profile unreachable. Returning null lets the
     * client fall back to showing the account without contact details.
     */
    private String decrypt(PiiToken token, String field, UUID userId) {
        if (token == null) {
            return null;
        }
        try {
            return piiTokenizer.decrypt(token.getId()).orElse(null);
        } catch (RuntimeException e) {
            log.warn("Could not decrypt {} for user {}: {}", field, userId, e.getMessage());
            return null;
        }
    }

    @Value("${app.security.anti-enumeration.enabled:true}")
    private boolean antiEnumerationEnabled;

    @Override
    public OtpSentResponse registerNewUser(RegisterRequest registerRequest, String ipAddress, String userAgent) {
        boolean emailExists = existsFor(registerRequest.getEmail(), true);
        boolean phoneExists = existsFor(registerRequest.getPhone(), false);

        if (emailExists || phoneExists) {
            if (emailExists) {
                throw new AuthException(ErrorCode.USER_ALREADY_EXISTS_WITH_EMAIL,
                        "A user with this email already exists");
            }
            throw new AuthException(ErrorCode.USER_ALREADY_EXISTS_WITH_PHONE,
                    "A user with this phone number already exists");
        }

        if (antiEnumerationEnabled && (emailExists || phoneExists)) {
            // SECURITY: respond exactly like a fresh registration so an attacker
            // cannot probe which emails/phones hold accounts. No OTP is sent, and
            // the decoy user_id cannot pass OTP verification.
            log.warn("Registration blocked for existing account (emailExists={}, phoneExists={}, ip={})",
                    emailExists, phoneExists, ipAddress);
            return new OtpSentResponse(UUID.randomUUID(), "OTP sent", 180);
        }

        var phoneToken = piiTokenizer.findOrCreate(registerRequest.getPhone(), PiiType.PHONE);
        var emailToken = piiTokenizer.findOrCreate(registerRequest.getEmail(), PiiType.EMAIL);
        String encodedPass = passwordEncoder.encode(registerRequest.getPassword());
        User newUser = User.of(registerRequest, encodedPass, phoneToken, emailToken);
        newUser.setIsVerified(false);
        newUser.setActive(false);
        User savedUser = userRepository.save(newUser);
        int ttl = otpIssuanceService.issue(savedUser, OtpPurpose.REGISTER);
        auditService.log(AuditEvent.REGISTER, savedUser.getId(), ipAddress, userAgent);
        auditService.log(AuditEvent.OTP_SENT, savedUser.getId(), ipAddress, userAgent,
                "{\"purpose\":\"REGISTER\"}");
        return new OtpSentResponse(savedUser.getId(),"OTP sent",ttl);
    }

    @Override
    @Transactional
    public RestApiResponse<User> registerUser(RegisterRequest registrationRequest) {
        if (registrationRequest == null) {
            return Utils.buildErrorRestResponse(HttpStatus.BAD_REQUEST, "regRequest", "Registration request must not be null");
        }
        log.debug("Registering new user : name = {}", registrationRequest.getFirstName());

        /*boolean emailExists = userRepository.existsByEmail(registrationRequest.getEmail());
        boolean phoneExists = userRepository.existsByPhone(registrationRequest.getPhone());*/
        boolean emailExists = false,phoneExists = false;
            if (emailExists || phoneExists) {
                String message = emailExists && phoneExists ? "Email and Phone number already in use"
                                : emailExists ? "Email already in use"
                                : "Phone number already in use";
                log.info("Duplicate found : "+message);
                return Utils.buildErrorRestResponse(HttpStatus.CONFLICT, "email/password", message);
            }
            try {
                String encodedPassword = passwordEncoder.encode(registrationRequest.getPassword());
                User newUser = User.of(registrationRequest, encodedPassword, null, null);
                // update geolocation after otp verification of new flow
                GeoLocation geo = newUser.getGeoLocation();
                if(geo != null && geo.getCity() != null &&
                        (geo.getLatitude() == null || geo.getLongitude() == null)){
                    newUser.getGeoLocation().setGeoStatus(GeoStatus.PENDING);
                }
                else {
                    newUser.setGeoLocation(geo);
                    newUser.getGeoLocation().setGeoStatus(GeoStatus.COMPLETED);
                }

                User savedUser = userRepository.save(newUser);
                log.info("User saved to db: userId = {}, name = {}", savedUser.getId(), savedUser.getFirstName());

                UserRegisteredEvent event = UserRegisteredEvent.from(savedUser);
                publishAfterCommit(event);
                log.info("Published user-registered event for userId={}", savedUser.getId());
                return Utils.buildSuccessRestResponse(HttpStatus.CREATED,"Registration successful", savedUser);

            } catch (DataIntegrityViolationException e) {
                log.warn("Unique constraint violation during registration for email={}: {}",
                        registrationRequest.getEmail(), e.getMessage());
                return Utils.buildErrorRestResponse(HttpStatus.CONFLICT, "email/password", "Email or phone number already in use");
            } catch (Exception e) {
                log.error("Registration failed for username={}: {}", registrationRequest.getFirstName(), e.getMessage(), e);
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return Utils.buildErrorRestResponse(HttpStatus.INTERNAL_SERVER_ERROR, "","Registration failed");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public User findByPhone(String phone) {
        return findByIdentifier(phone, LoginIdentifierType.PHONE);
    }

    @Override
    @Transactional(readOnly = true)
    public User findByIdentifier(String identifier, LoginIdentifierType identifierType) {
        if (identifier == null || identifier.isBlank() || identifierType == null) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "Identifier and identifier type are required");
        }

        PiiToken token = piiTokenizer.findByPlaintext(identifier)
                .orElseThrow(() ->
                        new AuthException(ErrorCode.USER_NOT_FOUND, "No account found"));

        PiiType expectedType = switch (identifierType) {
            case EMAIL -> PiiType.EMAIL;
            case PHONE -> PiiType.PHONE;
        };
        if (token.getPiiType() != expectedType) {
            log.warn("Identifier type mismatch: expected={}, actual={}", expectedType, token.getPiiType());
            throw new AuthException(ErrorCode.USER_NOT_FOUND, "No account found");
        }

        Optional<User> user = switch (identifierType) {
            case EMAIL -> userRepository.findUserWithRolesAndPermissionsByEmailToken(token);
            case PHONE -> userRepository.findUserWithRolesAndPermissionsByPhoneToken(token);
        };
        return user.orElseThrow(() ->
                new AuthException(ErrorCode.USER_NOT_FOUND, "No account found"));
    }

    @Override
    public boolean existByEmailToken(PiiToken emailToken) {
        return userRepository.existsByEmailToken(emailToken);
    }

    @Override
    public boolean existByPhoneToken(PiiToken phoneToken) {
        return userRepository.existsByPhoneToken(phoneToken);
    }

    private boolean existsFor(String plaintext, boolean isEmail) {
        if (!piiTokenizer.exists(plaintext)) {
            return false;
        }
        return piiTokenizer.findByPlaintext(plaintext)
                .map(token -> isEmail ? existByEmailToken(token) : existByPhoneToken(token))
                .orElse(false);
    }

    @Override
    public boolean existsByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return false;
        }
        boolean isEmail = identifier.contains("@");
        return existsFor(identifier.trim().toLowerCase(), isEmail);
    }

    @Override
    @Transactional
    public User saveUser(User user) {
        return userRepository.save(user);
    }

    @Override
    @Transactional
    public User markVerified(User user) {
        user.markVerified();
        return saveUser(user);
    }

    @Override
    public User getUserWithRolePermissions(UUID userId) {
        log.debug("====== Came to get role permissions for userId : {} ==========", userId);
        User userWithRolePermissions = userRepository.findUserWithRolesAndPermissionsById(userId)
                .orElseThrow(() -> {
                    log.error("User not found while getting role permissions for userId: {}", userId);
                    return new UserNotFoundException("User not found: " + userId);
                });
        log.debug("Roles for userId: {} = {}", userId, userWithRolePermissions.getRoles());
        return userWithRolePermissions;
    }

    @Override
    @Transactional
    public User completeRegistrationAfterOtpVerification(User user) {
        if (user.getIsVerified()) {
            throw new AuthException(ErrorCode.ALREADY_VERIFIED,"User is already verified");
        }
        Role defaultRole = roleRepository.findByName(ROLE_DEFAULT)
                .orElseThrow(() ->
                        new IllegalStateException("Default role not configured: " + ROLE_DEFAULT));
        user.markVerified();
        user.setActive(true);
        user.resetFailedOtpAttempts();
        user.addRole(defaultRole);
        User geoEnhancedUser = getGeoEnhancedUser(user);
        UserRegisteredEvent event = UserRegisteredEvent.from(geoEnhancedUser);
        publishAfterCommit(event);
        return user;
    }

    @Override
    public User completeLoginAfterOtpVerification(User user) {
        if (!Boolean.TRUE.equals(user.getIsVerified())) {
            throw new AuthException(ErrorCode.USER_NOT_VERIFIED,"User account is not verified");
        }
        user.setActive(true);
        user.resetFailedOtpAttempts();
        return user;
    }

 /*   @Override
    public int registerFailedOtpAttempt(UUID userId, int maxAttempts, Instant lockedUntil) {
        return userRepository.registerFailedOtpAttempt(userId,maxAttempts,lockedUntil);
    }*/


    private User getGeoEnhancedUser(User newUser) {
           GeoResponse geoResponse = geoLocationService.getLatLong(newUser.getGeoLocation().getCity());
           if(geoResponse.isSuccess()){
               log.info("Updating user Geo location : {}", geoResponse);
               newUser.getGeoLocation().setLongitude(geoResponse.getLongitude());
               newUser.getGeoLocation().setLatitude(geoResponse.getLatitude());
           }
       return newUser;
    }

    private void publishAfterCommit(BaseEvent event) {
        if(TransactionSynchronizationManager.isSynchronizationActive()){
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            publishSafely(event);
                        }
                    }
            );
        }
        else {
            publishSafely(event);
        }
    }

    /**
     * A downstream event failure must not turn an already-committed
     * registration or OTP verification into an error response for the client.
     */
    private void publishSafely(BaseEvent event) {
        try {
            eventProducer.publishEvent(event);
            log.info("User register event published: eventId={}, aggregateId={}",
                    event.getEventId(), event.getAggregateId());
        } catch (Exception e) {
            log.error("Failed to publish user-registered event: eventId={}, aggregateId={}",
                    event.getEventId(), event.getAggregateId(), e);
        }
    }

}
