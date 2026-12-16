package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.request.application.service.RequestDeadlinePolicy;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A request stays open until it is needed, and never less than its urgency allows. */
class RequestDeadlineTest {

    private final RequestDeadlinePolicy policy = new RequestDeadlinePolicy(72, 24, 6, 30);

    @Test
    void deadline_isTheNeededByTimeWhenThatIsLater() {
        Instant nextWeek = Instant.now().plus(Duration.ofDays(7));

        assertEquals(LocalDateTime.ofInstant(nextWeek, ZoneId.systemDefault()),
                policy.initialDeadline(RequestUrgency.ROUTINE, nextWeek));
    }

    @Test
    void deadline_fallsBackToTheUrgencyLimit() {
        assertHoursFromNow(6, policy.initialDeadline(RequestUrgency.CRITICAL, null));
        assertHoursFromNow(24, policy.initialDeadline(RequestUrgency.URGENT, null));
        assertHoursFromNow(72, policy.initialDeadline(RequestUrgency.ROUTINE, null));
        assertHoursFromNow(6, policy.initialDeadline(RequestUrgency.CRITICAL,
                Instant.now().plus(Duration.ofHours(4))));
        assertHoursFromNow(6, policy.initialDeadline(RequestUrgency.CRITICAL,
                Instant.now().minus(Duration.ofDays(1))));
    }

    @Test
    void deadline_refusesADateTooFarAhead() {
        AuthException error = assertThrows(AuthException.class, () -> policy.initialDeadline(
                RequestUrgency.ROUTINE, Instant.now().plus(Duration.ofDays(31))));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
    }

    @Test
    void restart_givesAFullUrgencyWindowButNeverShortensTheDeadline() {
        BloodRequest request = new BloodRequest();
        request.setUrgency(RequestUrgency.CRITICAL);
        request.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        policy.restart(request);
        assertHoursFromNow(6, request.getExpiresAt());

        LocalDateTime nextWeek = LocalDateTime.now().plusDays(7);
        request.setExpiresAt(nextWeek);
        policy.restart(request);
        assertEquals(nextWeek, request.getExpiresAt());
    }

    private static void assertHoursFromNow(long hours, LocalDateTime deadline) {
        Duration difference = Duration.between(LocalDateTime.now().plusHours(hours), deadline).abs();
        assertTrue(difference.compareTo(Duration.ofMinutes(1)) < 0, "expected ~" + hours + "h, got " + deadline);
    }
}
