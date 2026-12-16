package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.auth.application.service.OtpService;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PiiService;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpFailureTracker;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpCode;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.repository.OtpCodeRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.InvalidOtpException;
import com.bd.blooddonorfinder.shared.exception.OtpAlreadyUsedException;
import com.bd.blooddonorfinder.shared.exception.OtpExpiredException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.utils.HashUtils;
import com.bd.blooddonorfinder.shared.ratelimit.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    private static final String HASH_KEY = "test-otp-hash-key";
    private static final String RAW_OTP = "123456";

    @Mock
    private OtpCodeRepository otpCodeRepository;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private PiiService piiService;
    @Mock
    private OtpFailureTracker otpFailureTracker;
    @Mock
    private RateLimiter rateLimiter;

    private OtpService otpService;
    private User user;

    @BeforeEach
    void setUp() {
        otpService = new OtpService(
                otpCodeRepository, redisTemplate, piiService, otpFailureTracker, rateLimiter);
        ReflectionTestUtils.setField(otpService, "otpHashKey", HASH_KEY);

        user = new User();
        user.setId(UUID.randomUUID());
    }

    @Test
    void verifyOtp_shouldRejectWrongOtpAndRecordFailure() {
        OtpCode activeOtp = activeOtp("different-hash");
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.of(activeOtp));

        InvalidOtpException exception = assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.INVALID_OTP, exception.getErrorCode());
        verify(otpFailureTracker).recordFailure(
                eq(user.getId()), eq(5), any(Instant.class));
    }

    @Test
    void verifyOtp_shouldReportAlreadyUsedOtpWhenNoActiveOtpExists() {
        OtpCode usedOtp = activeOtp("used-hash");
        usedOtp.markUsed();
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.empty());
        when(otpCodeRepository.findFirstByUserAndPurposeOrderByCreatedAtDesc(
                user, OtpPurpose.REGISTER)).thenReturn(Optional.of(usedOtp));

        OtpAlreadyUsedException exception = assertThrows(OtpAlreadyUsedException.class,
                () -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.OTP_ALREADY_USED, exception.getErrorCode());
        verifyNoInteractions(otpFailureTracker);
    }

    @Test
    void verifyOtp_shouldReportExpiredOtpWhenNoOtpWasIssued() {
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.empty());
        when(otpCodeRepository.findFirstByUserAndPurposeOrderByCreatedAtDesc(
                user, OtpPurpose.REGISTER)).thenReturn(Optional.empty());

        OtpExpiredException exception = assertThrows(OtpExpiredException.class,
                () -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.OTP_EXPIRED, exception.getErrorCode());
    }

    @Test
    void verifyOtp_shouldMarkMatchingOtpAsUsed() {
        OtpCode activeOtp = activeOtp(hash(RAW_OTP));
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.of(activeOtp));
        when(otpCodeRepository.markAsUsed(any(), any(Instant.class))).thenReturn(1);

        assertDoesNotThrow(() -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        verify(otpCodeRepository).markAsUsed(eq(activeOtp.getId()), any(Instant.class));
        verifyNoInteractions(otpFailureTracker);
    }

    @Test
    void verifyOtp_shouldReportAlreadyUsedWhenConcurrentRequestWon() {
        OtpCode activeOtp = activeOtp(hash(RAW_OTP));
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.of(activeOtp));
        when(otpCodeRepository.markAsUsed(any(), any(Instant.class))).thenReturn(0);

        OtpAlreadyUsedException exception = assertThrows(OtpAlreadyUsedException.class,
                () -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.OTP_ALREADY_USED, exception.getErrorCode());
    }

    @Test
    void verifyOtp_shouldAcceptDevFixedOtpWhenEnabled() {
        ReflectionTestUtils.setField(otpService, "devFixedOtpCode", RAW_OTP);
        // active row was issued for a different code; the fixed code must still win
        OtpCode activeOtp = activeOtp(hash("999999"));
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.of(activeOtp));
        when(otpCodeRepository.markAsUsed(any(), any(Instant.class))).thenReturn(1);

        assertDoesNotThrow(() -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        verify(otpCodeRepository).markAsUsed(eq(activeOtp.getId()), any(Instant.class));
        verifyNoInteractions(otpFailureTracker);
    }

    @Test
    void verifyOtp_shouldIgnoreDevFixedOtpWhenDisabled() {
        // devFixedOtpCode defaults to empty (prod); RAW_OTP is not the issued code
        OtpCode activeOtp = activeOtp(hash("999999"));
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.of(activeOtp));

        InvalidOtpException exception = assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.INVALID_OTP, exception.getErrorCode());
        verify(otpFailureTracker).recordFailure(eq(user.getId()), eq(5), any(Instant.class));
    }

    @Test
    void verifyOtp_shouldRejectOtherCodesWhenDevFixedOtpEnabled() {
        ReflectionTestUtils.setField(otpService, "devFixedOtpCode", RAW_OTP);
        String wrongOtp = "654321";
        OtpCode activeOtp = activeOtp(hash("999999"));
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.of(activeOtp));

        InvalidOtpException exception = assertThrows(InvalidOtpException.class,
                () -> otpService.verifyOtp(user, wrongOtp, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.INVALID_OTP, exception.getErrorCode());
        verify(otpFailureTracker).recordFailure(eq(user.getId()), eq(5), any(Instant.class));
    }

    @Test
    void verifyOtp_devFixedOtpRequiresActiveIssuedOtp() {
        ReflectionTestUtils.setField(otpService, "devFixedOtpCode", RAW_OTP);
        when(otpCodeRepository.findActiveOtp(eq(user), eq(OtpPurpose.REGISTER), any(Instant.class)))
                .thenReturn(Optional.empty());
        when(otpCodeRepository.findFirstByUserAndPurposeOrderByCreatedAtDesc(
                user, OtpPurpose.REGISTER)).thenReturn(Optional.empty());

        OtpExpiredException exception = assertThrows(OtpExpiredException.class,
                () -> otpService.verifyOtp(user, RAW_OTP, OtpPurpose.REGISTER));

        assertEquals(ErrorCode.OTP_EXPIRED, exception.getErrorCode());
        verifyNoInteractions(otpFailureTracker);
    }

    private OtpCode activeOtp(String codeHash) {
        return OtpCode.of(user, codeHash, OtpPurpose.REGISTER,
                Instant.now().plusSeconds(180));
    }

    private String hash(String otp) {
        return HashUtils.hmacSha256Hex(
                HASH_KEY, user.getId() + ":" + OtpPurpose.REGISTER.name() + ":" + otp);
    }
}
