package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.auth.application.dto.OtpSentResponse;
import com.bd.blooddonorfinder.modules.auth.application.service.otp.OtpIssuanceService;
import com.bd.blooddonorfinder.modules.auth.domain.model.OtpPurpose;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationManager;
import com.bd.blooddonorfinder.modules.user.application.service.RegistrationService;
import com.bd.blooddonorfinder.modules.user.application.service.UserAnonymizer;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import com.bd.blooddonorfinder.worker.service.GeoEnrichmentQueue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegistrationServiceTest {

    private static final String EMAIL = "rahim@example.com";
    private static final String PHONE = "+8801711111111";
    private static final UUID NEW_ID = UUID.randomUUID();

    @Mock
    private UserRepository userRepository;
    @Mock
    private PiiTokenizer piiTokenizer;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private OtpIssuanceService otpIssuanceService;
    @Mock
    private UserAnonymizer userAnonymizer;
    @Mock
    private NotificationManager notificationManager;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> redisValues;
    @Mock
    private AuditService auditService;
    @Mock
    private GeoEnrichmentQueue geoEnrichmentQueue;
    @InjectMocks
    private RegistrationService service;

    private final PiiToken emailToken = mock(PiiToken.class);
    private final PiiToken phoneToken = mock(PiiToken.class);

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(redisValues);
        when(redisValues.setIfAbsent(any(), any(), any())).thenReturn(true, false);
        when(piiTokenizer.findByPlaintext(EMAIL)).thenReturn(Optional.of(emailToken));
        when(piiTokenizer.findByPlaintext(PHONE)).thenReturn(Optional.of(phoneToken));
        when(userRepository.save(any())).thenAnswer(call -> {
            User user = call.getArgument(0);
            user.setId(NEW_ID);
            return user;
        });
    }

    @Test
    void newPerson_getsACode() {
        OtpSentResponse response = register();

        assertEquals(NEW_ID, response.userId());
        verify(otpIssuanceService).issue(any(), eq(OtpPurpose.REGISTER));
    }

    @Test
    void existingAccount_getsTheSameAnswerAndOneEmail() {
        User owner = account(true);
        when(userRepository.findByEmailToken(emailToken)).thenReturn(Optional.of(owner));
        when(userRepository.findByPhoneToken(phoneToken)).thenReturn(Optional.of(owner));

        OtpSentResponse response = register();
        register();

        OtpSentResponse fresh = new OtpSentResponse(response.userId(), "OTP sent", 180);
        assertEquals(fresh, response);
        assertNotEquals(owner.getId(), response.userId());
        verify(passwordEncoder, times(2)).encode(any());
        verify(notificationManager, times(1)).notifyExistingAccount(owner);
        verify(userRepository, never()).save(any());
        verifyNoInteractions(otpIssuanceService, userAnonymizer);
    }

    @Test
    void unconfirmedAccounts_areReplacedRatherThanHandedOver() {
        User sameEmail = account(false);
        User samePhone = account(false);
        when(userRepository.findByEmailToken(emailToken)).thenReturn(Optional.of(sameEmail));
        when(userRepository.findByPhoneToken(phoneToken)).thenReturn(Optional.of(samePhone));

        OtpSentResponse response = register();

        assertEquals(NEW_ID, response.userId());
        verify(userAnonymizer).anonymize(sameEmail);
        verify(userAnonymizer).anonymize(samePhone);
        verifyNoInteractions(notificationManager);
    }

    @Test
    void unconfirmedAccount_staysWhenTheOtherDetailBelongsToSomeone() {
        User samePhone = account(true);
        when(userRepository.findByEmailToken(emailToken)).thenReturn(Optional.of(account(false)));
        when(userRepository.findByPhoneToken(phoneToken)).thenReturn(Optional.of(samePhone));

        register();

        verify(notificationManager).notifyExistingAccount(samePhone);
        verifyNoInteractions(userAnonymizer);
    }

    @Test
    void townWithoutPosition_isLookedUpInTheBackground() {
        register();

        verify(geoEnrichmentQueue).enrichSoon(NEW_ID);
    }

    @Test
    void positionFromTheDevice_needsNoLookup() {
        LocationInput here = town();
        here.setLatitude(new BigDecimal("23.85"));
        here.setLongitude(new BigDecimal("90.26"));

        register(here);

        verifyNoInteractions(geoEnrichmentQueue);
    }

    private static LocationInput town() {
        LocationInput town = new LocationInput();
        town.setCity("Savar");
        return town;
    }

    private OtpSentResponse register() {
        return register(town());
    }

    private OtpSentResponse register(LocationInput location) {
        RegisterRequest request = new RegisterRequest();
        request.setGeoLocation(location);
        request.setEmail(EMAIL);
        request.setPhone(PHONE);
        request.setPassword("Password@123");
        return service.register(request, "ip", "agent");
    }

    private static User account(boolean confirmed) {
        User user = new User("Rahim", "Uddin", null);
        user.setId(UUID.randomUUID());
        user.setIsVerified(confirmed);
        user.setActive(confirmed);
        return user;
    }
}
