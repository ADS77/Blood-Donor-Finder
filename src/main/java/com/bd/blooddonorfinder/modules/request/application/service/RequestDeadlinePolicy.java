package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Decides how long a request keeps looking for donors before it expires. */
@Component
public class RequestDeadlinePolicy {

    private final long routineTtlHours;
    private final long urgentTtlHours;
    private final long criticalTtlHours;
    private final long maxLeadDays;

    public RequestDeadlinePolicy(@Value("${app.request.ttl-hours.routine:72}") long routineTtlHours,
                                 @Value("${app.request.ttl-hours.urgent:24}") long urgentTtlHours,
                                 @Value("${app.request.ttl-hours.critical:6}") long criticalTtlHours,
                                 @Value("${app.request.max-lead-days:30}") long maxLeadDays) {
        this.routineTtlHours = routineTtlHours;
        this.urgentTtlHours = urgentTtlHours;
        this.criticalTtlHours = criticalTtlHours;
        this.maxLeadDays = maxLeadDays;
    }

    /** When the blood is needed, or the urgency's time limit if that is later. */
    public LocalDateTime initialDeadline(RequestUrgency urgency, Instant neededBy) {
        LocalDateTime urgencyLimit = urgencyLimitFromNow(urgency);
        if (neededBy == null) {
            return urgencyLimit;
        }
        if (neededBy.isAfter(Instant.now().plus(Duration.ofDays(maxLeadDays)))) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Blood can be requested at most " + maxLeadDays + " days ahead");
        }
        return later(LocalDateTime.ofInstant(neededBy, ZoneId.systemDefault()), urgencyLimit);
    }

    /**
     * Gives the request a full urgency window again. Called when a donor joins
     * and when it goes back to searching, so donors who are already committed
     * do not lose it moments later. Never shortens the deadline.
     */
    public void restart(BloodRequest request) {
        LocalDateTime urgencyLimit = urgencyLimitFromNow(request.getUrgency());
        request.setExpiresAt(request.getExpiresAt() == null
                ? urgencyLimit : later(request.getExpiresAt(), urgencyLimit));
    }

    private LocalDateTime urgencyLimitFromNow(RequestUrgency urgency) {
        return LocalDateTime.now().plusHours(switch (urgency) {
            case ROUTINE -> routineTtlHours;
            case URGENT -> urgentTtlHours;
            case CRITICAL -> criticalTtlHours;
        });
    }

    private static LocalDateTime later(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
