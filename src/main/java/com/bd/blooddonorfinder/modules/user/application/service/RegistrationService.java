package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.auth.application.dto.OtpSentResponse;
import com.bd.blooddonorfinder.modules.auth.application.service.OtpService;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpIssuanceService;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiType;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationManager;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import com.bd.blooddonorfinder.worker.service.GeoEnrichmentQueue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Starts a registration and sends its code.
 *
 * <p>The answer never tells whether the email address or phone number already
 * has an account; the owner of that account is told by email instead.</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RegistrationService {

    private static final String NOTICE_KEY_PREFIX = "signup:notice:";
    private static final Duration NOTICE_INTERVAL = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final PiiTokenizer piiTokenizer;
    private final PasswordEncoder passwordEncoder;
    private final OtpIssuanceService otpIssuanceService;
    private final UserAnonymizer userAnonymizer;
    private final NotificationManager notificationManager;
    private final StringRedisTemplate redisTemplate;
    private final AuditService auditService;
    private final GeoEnrichmentQueue geoEnrichmentQueue;

    @Transactional
    public OtpSentResponse register(RegisterRequest request, String ipAddress, String userAgent) {
        // Hashed before the lookup: it is the slow part, and must take as long for known accounts
        String passwordHash = passwordEncoder.encode(request.getPassword());
        Collection<User> matches = findAccounts(request);
        List<User> owners = matches.stream().filter(user -> !wasNeverConfirmed(user)).toList();
        if (!owners.isEmpty()) {
            log.info("Registration attempt for an existing account, ip={}", ipAddress);
            owners.forEach(this::tellOwner);
            return codeSent(UUID.randomUUID()); // nobody has this id, so no code can confirm it
        }

        // Never hand an unconfirmed account over to the next person who types its
        // email address: its owner could confirm it with someone else's password.
        matches.forEach(userAnonymizer::anonymize);
        return createAccount(request, passwordHash, ipAddress, userAgent);
    }

    private OtpSentResponse createAccount(RegisterRequest request, String passwordHash,
                                          String ipAddress, String userAgent) {
        User user = User.of(request, passwordHash,
                piiTokenizer.findOrCreate(request.getPhone(), PiiType.PHONE),
                piiTokenizer.findOrCreate(request.getEmail(), PiiType.EMAIL));
        user.setIsVerified(false);
        user.setActive(false);
        User saved = userRepository.save(user);
        otpIssuanceService.issue(saved, OtpPurpose.REGISTER);
        auditService.log(AuditEvent.REGISTER, saved.getId(), ipAddress, userAgent);
        auditService.log(AuditEvent.OTP_SENT, saved.getId(), ipAddress, userAgent, "{\"purpose\":\"REGISTER\"}");
        if (!saved.getGeoLocation().hasCoordinates()) {
            // Usually done before the code is typed in
            geoEnrichmentQueue.enrichSoon(saved.getId());
        }
        return codeSent(saved.getId());
    }

    private Collection<User> findAccounts(RegisterRequest request) {
        Optional<User> byEmail = piiTokenizer.findByPlaintext(request.getEmail())
                .flatMap(userRepository::findByEmailToken);
        Optional<User> byPhone = piiTokenizer.findByPlaintext(request.getPhone())
                .flatMap(userRepository::findByPhoneToken);
        Map<UUID, User> byId = Stream.of(byEmail, byPhone)
                .flatMap(Optional::stream)
                .collect(Collectors.toMap(User::getId, Function.identity(), (first, same) -> first));
        return byId.values();
    }

    private static boolean wasNeverConfirmed(User user) {
        return !Boolean.TRUE.equals(user.getIsVerified()) && !user.isActive();
    }

    /** At most one email an hour, or this would be a way to flood someone's inbox. */
    private void tellOwner(User owner) {
        Boolean first = redisTemplate.opsForValue()
                .setIfAbsent(NOTICE_KEY_PREFIX + owner.getId(), "1", NOTICE_INTERVAL);
        if (Boolean.TRUE.equals(first)) {
            notificationManager.notifyExistingAccount(owner);
        }
    }

    private static OtpSentResponse codeSent(UUID userId) {
        return new OtpSentResponse(userId, "OTP sent", OtpService.OTP_TTL_SECONDS);
    }
}
