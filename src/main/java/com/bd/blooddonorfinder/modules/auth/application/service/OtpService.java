package com.bd.blooddonorfinder.modules.auth.application.service;

import com.bd.blooddonorfinder.shared.exception.*;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpCode;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.repository.OtpCodeRepository;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PiiService;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpFailureTracker;
import com.bd.blooddonorfinder.shared.ratelimit.RateLimiter;
import com.bd.blooddonorfinder.shared.utils.HashUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
public class OtpService {

    /**
     * One shared, actionable message for every "no active OTP" path — known
     * and unknown users alike, so the response never reveals whether an
     * account exists. The login and register flows both issue a fresh OTP,
     * which is the user's self-service way out; support is the fallback when
     * mail never arrives (e.g. parked FAILED in the email outbox).
     */
    public static final String NO_ACTIVE_OTP_MESSAGE =
            "No active OTP found. Log in or register again to receive a fresh OTP; "
                    + "if the email never arrives, contact support.";

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    public static final int OTP_TTL_SECONDS = 180;
    private static final int MAX_OTP_REQUESTS_PER_HOUR = 10;
    private static final Duration OTP_REQUEST_WINDOW = Duration.ofHours(1);
    private static final int OTP_MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_MINUTES = 15L;
    private static final String PREFIX_OTP_RATE_LIMIT = "otp:rl:";
    private static final String PREFIX_OTP_STATE = "otp:";

    /**
     * The freshly generated OTP and its lifetime. The plain code must only be
     * handed to an OTP delivery channel and must never be logged.
     */
    public record GeneratedOtp(String code, int ttlSeconds) {

        /**
         * Keeps the plain OTP out of logs if the result is ever interpolated.
         */
        @Override
        public String toString() {
            return "GeneratedOtp[ttlSeconds=" + ttlSeconds + "]";
        }
    }

    private final OtpCodeRepository otpCodeRepository;
    private final RedisTemplate<String, Object>redisTemplate;
    private final PiiService piiService;
    private final OtpFailureTracker otpFailureTracker;
    private final RateLimiter rateLimiter;

    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${sondhan.otp.hash-key}")
    private String otpHashKey;

    /**
     * Fixed OTP accepted for every user while the dev profile is active.
     * Empty/unset in every other profile, so verification falls through to the
     * normal salted-hash comparison. Never log the code with real users around.
     */
    @Value("${sondhan.otp.dev-fixed-code:}")
    private String devFixedOtpCode;


    public OtpService(OtpCodeRepository otpCodeRepository,
                      RedisTemplate<String, Object> redisTemplate,
                      PiiService piiService,
                      OtpFailureTracker otpFailureTracker,
                      RateLimiter rateLimiter) {
        this.otpCodeRepository = otpCodeRepository;
        this.redisTemplate = redisTemplate;
        this.piiService = piiService;
        this.otpFailureTracker = otpFailureTracker;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Generates, hashes and persists a new OTP. Delivery is intentionally not
     * part of this responsibility; callers issue the OTP through
     * {@code OtpIssuanceService}.
     */
    @Transactional
    public GeneratedOtp generate(User user, OtpPurpose purpose){
        String phone = piiService.decryptPhone(user);
        String email = piiService.decryptEmail(user);
        enforceRateLimit(phone);
        enforceRateLimit(email);
        otpCodeRepository.invalidatePreviousOtps(user, purpose, Instant.now());
        String plainOtp = generateOtp();
        // Per-OTP random salt layered over the server-side HMAC key: a leaked
        // code_hash column cannot be brute-forced offline without the key.
        String salt = generateSalt();
        String otpHash = hashOtp(user, purpose, plainOtp, salt);
        Instant expiresAt = Instant.now().plusSeconds(OTP_TTL_SECONDS);
        otpCodeRepository.save(OtpCode.of(user, otpHash, salt, purpose, expiresAt));
        String redisOtpKey = PREFIX_OTP_STATE + user.getId() + ":"+purpose.name();
        redisTemplate.opsForValue().set(redisOtpKey, 1, OTP_TTL_SECONDS, TimeUnit.SECONDS);
        return new GeneratedOtp(plainOtp, OTP_TTL_SECONDS);
    }

    @Transactional
    public void verifyOtp(User user, String rawOtp, OtpPurpose purpose){
        OtpCode otpCode = otpCodeRepository
                .findActiveOtp(user,purpose,Instant.now())
                .orElseThrow(() -> noActiveOtpException(user, purpose));
        log.debug("Found active otp code for {}, usedId: {}", purpose, user.getId());

        if (isDevFixedOtp(rawOtp)) {
            log.warn("Dev fixed OTP accepted for userId={}, purpose={}. Never enable "
                    + "sondhan.otp.dev-fixed-code outside development.", user.getId(), purpose);
        } else {
            // Salted rows are current; null salt is a legacy row created before V33.
            String submittedHash = otpCode.getSalt() != null
                    ? hashOtp(user, purpose, rawOtp, otpCode.getSalt())
                    : hashOtp(user, purpose, rawOtp);
            if(!submittedHash.equals(otpCode.getCodeHash())){
                handleFailedAttempt(user);
                throw new InvalidOtpException(ErrorCode.INVALID_OTP, "OTP is incorrect");
            }
        }
        log.debug("Otp verification successful for {}, usedId: {}", purpose, user.getId());
        int update = otpCodeRepository.markAsUsed(otpCode.getId(),Instant.now());
        if(update != 1){
            throw new OtpAlreadyUsedException(ErrorCode.OTP_ALREADY_USED, "OTP has already been used");
        }
    }

    /**
     * Reports an already-used OTP as such, while a missing or expired OTP keeps
     * the existing "request a new one" contract.
     */
    private AuthException noActiveOtpException(User user, OtpPurpose purpose) {
        Optional<OtpCode> latestOtp =
                otpCodeRepository.findFirstByUserAndPurposeOrderByCreatedAtDesc(user, purpose);
        if (latestOtp.isPresent() && latestOtp.get().isUsed()) {
            return new OtpAlreadyUsedException(
                    ErrorCode.OTP_ALREADY_USED, "OTP has already been used");
        }
        return new OtpExpiredException(
                ErrorCode.OTP_EXPIRED, NO_ACTIVE_OTP_MESSAGE);
    }

    private void handleFailedAttempt(User user) {
        Instant lockedUntil = Instant.now().plus(Duration.ofMinutes(LOCKOUT_MINUTES));
        otpFailureTracker.recordFailure(user.getId(), OTP_MAX_FAILED_ATTEMPTS, lockedUntil);
        log.warn("Otp verification failed for userId: {}", user.getId());
    }

    private String generateOtp() {
        int code = 100_000+secureRandom.nextInt(900_000);
        return String.valueOf(code);
    }

    /**
     * True only when a dev fixed code is configured (dev profile) and the
     * submitted OTP matches it. A missing active OTP still fails beforehand, so
     * the fixed code cannot be used to bypass the issue step.
     */
    private boolean isDevFixedOtp(String rawOtp) {
        return devFixedOtpCode != null && !devFixedOtpCode.isBlank()
                && devFixedOtpCode.equals(rawOtp);
    }

    private String hashOtp(User user, OtpPurpose purpose, String otp) {
        return hashOtp(user, purpose, otp, null);
    }

    private String hashOtp(User user, OtpPurpose purpose, String otp, String salt) {
        String binding = user.getId() + ":" + purpose.name() + ":" + otp;
        if (salt != null) {
            binding = salt + ":" + binding;
        }
        return HashUtils.hmacSha256Hex(otpHashKey, binding);
    }

    private String generateSalt() {
        byte[] salt = new byte[32];
        secureRandom.nextBytes(salt);
        StringBuilder sb = new StringBuilder(salt.length * 2);
        for (byte b : salt) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private void enforceRateLimit(String rlKey) {
        String key = PREFIX_OTP_RATE_LIMIT+ HashUtils.sha256Hex(rlKey);
        if (!rateLimiter.tryAcquire(key, MAX_OTP_REQUESTS_PER_HOUR, OTP_REQUEST_WINDOW)) {
            throw  new AuthException(ErrorCode.RATE_LIMITED, "Too many OTP request, try again later!");
        }
    }
}
