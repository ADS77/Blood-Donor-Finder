package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitAction;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitTracker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RateLimitTrackerRepository extends JpaRepository<RateLimitTracker, UUID> {

    @Query("SELECT r FROM RateLimitTracker r WHERE r.user.id = :userId " +
           "AND r.actionType = :actionType AND r.windowEnd > :now")
    Optional<RateLimitTracker> findActiveWindow(@Param("userId") UUID userId,
                                               @Param("actionType") RateLimitAction actionType,
                                               @Param("now") Instant now);

    Optional<RateLimitTracker> findByUserIdAndActionTypeAndWindowStart(
            UUID userId, RateLimitAction actionType, Instant windowStart);

    void deleteByWindowEndBefore(Instant timestamp);
}
