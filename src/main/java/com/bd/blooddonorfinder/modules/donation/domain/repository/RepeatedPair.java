package com.bd.blooddonorfinder.modules.donation.domain.repository;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** A donor who donated more than once for the same requester. */
public record RepeatedPair(UUID donorId, String donorName, UUID requesterId, String requesterName,
                           long donations, Instant lastDonatedAt) {

    /** Donations further apart than this don't count as repeated. */
    public static final Duration PERIOD = Duration.ofDays(365);
}
