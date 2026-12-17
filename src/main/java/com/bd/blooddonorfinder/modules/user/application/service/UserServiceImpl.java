package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.shared.security.Role;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiType;
import com.bd.blooddonorfinder.payload.enums.LoginIdentifierType;
import com.bd.blooddonorfinder.payload.response.*;
import com.bd.blooddonorfinder.modules.user.application.dto.UserProfileDto;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.RoleRepository;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import com.bd.blooddonorfinder.shared.utils.Utils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class UserServiceImpl implements UserService{
    private final UserRepository userRepository;
    private final GenericKafkaEventProducer eventProducer;
    private final PasswordEncoder passwordEncoder;
    private final PiiTokenizer piiTokenizer;
    private final RoleRepository roleRepository;
    private final BlockService blockService;
    private final DonationGap donationGap;
    private final DonorCommitments donorCommitments;
    private final BadgeService badgeService;

    public UserServiceImpl(UserRepository userRepository,
                           GenericKafkaEventProducer eventProducer,
                           PasswordEncoder passwordEncoder,
                           PiiTokenizer piiTokenizer,
                           RoleRepository roleRepository,
                           BlockService blockService,
                           DonationGap donationGap,
                           DonorCommitments donorCommitments,
                           BadgeService badgeService) {
        this.userRepository = userRepository;
        this.eventProducer = eventProducer;
        this.passwordEncoder = passwordEncoder;
        this.piiTokenizer = piiTokenizer;
        this.roleRepository = roleRepository;
        this.blockService = blockService;
        this.donationGap = donationGap;
        this.donorCommitments = donorCommitments;
        this.badgeService = badgeService;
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
    public DonorDetailDto getDonorDetail(UUID donorId, UUID callerId) {
        // Only active accounts holding the donor role are donors. Unknown,
        // unverified, admin-only, hidden, resting, busy and blocked accounts all read the same 404 so
        // the endpoint cannot be used to probe account state.
        User donor = userRepository.findUserWithRolesAndPermissionsById(donorId)
                .filter(User::isActive)
                .filter(user -> donorId.equals(callerId) || canBeAsked(user))
                .filter(user -> !blockService.isBlockedBetween(callerId, donorId))
                .filter(user -> user.getRoles() != null && user.getRoles().stream()
                        .anyMatch(role -> AppPermissions.ROLE_DONOR.equals(role.getName())))
                .orElseThrow(() -> new UserNotFoundException("Donor not found"));
        return DonorDetailDto.from(donor, badgeService.titles(donorId));
    }

    private boolean canBeAsked(User donor) {
        return donor.canBeFound() && donationGap.hasPassedFor(donor) && !donorCommitments.isBusy(donor.getId());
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
        UserRegisteredEvent event = UserRegisteredEvent.from(user);
        publishAfterCommit(event);
        return user;
    }

 /*   @Override
    public int registerFailedOtpAttempt(UUID userId, int maxAttempts, Instant lockedUntil) {
        return userRepository.registerFailedOtpAttempt(userId,maxAttempts,lockedUntil);
    }*/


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
