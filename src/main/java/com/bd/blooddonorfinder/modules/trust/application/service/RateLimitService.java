package com.bd.blooddonorfinder.modules.trust.application.service;

import com.bd.blooddonorfinder.modules.trust.application.dto.RateLimitStatusDto;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitAction;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitConfig;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitTracker;
import com.bd.blooddonorfinder.modules.trust.domain.repository.RateLimitConfigRepository;
import com.bd.blooddonorfinder.modules.trust.domain.repository.RateLimitTrackerRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class RateLimitService {

    private final RateLimitTrackerRepository trackerRepository;
    private final RateLimitConfigRepository configRepository;
    private final UserRepository userRepository;

    @Transactional
    public boolean checkAndIncrementRateLimit(UUID userId, RateLimitAction action) {
        return tryConsume(userId, action, 1);
    }

    /** Counts {@code amount} actions at once, or none of them when they don't all fit in the window. */
    @Transactional
    public boolean tryConsume(UUID userId, RateLimitAction action, int amount) {
        RateLimitConfig config = configRepository.findById(action)
                .orElseThrow(() -> new RuntimeException("Rate limit config not found for " + action));

        if (!config.getIsEnabled()) {
            return true; // Rate limiting disabled for this action
        }

        Instant now = Instant.now();
        Optional<RateLimitTracker> trackerOpt = trackerRepository.findActiveWindow(userId, action, now);
        int used = trackerOpt.map(RateLimitTracker::getActionCount).orElse(0);
        if (used + amount > config.getMaxCount()) {
            log.warn("Rate limit exceeded for user {} action {}", userId, action);
            return false;
        }

        if (trackerOpt.isPresent()) {
            RateLimitTracker tracker = trackerOpt.get();
            tracker.incrementCount(amount);
            trackerRepository.save(tracker);
        } else {
            // Create new window
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new RuntimeException("User not found"));

            Instant windowStart = now;
            Instant windowEnd = now.plus(config.getWindowMinutes(), ChronoUnit.MINUTES);

            RateLimitTracker tracker = new RateLimitTracker();
            tracker.setUser(user);
            tracker.setActionType(action);
            tracker.setActionCount(amount);
            tracker.setWindowStart(windowStart);
            tracker.setWindowEnd(windowEnd);
            trackerRepository.save(tracker);
        }

        return true;
    }

    @Transactional(readOnly = true)
    public RateLimitStatusDto getRateLimitStatus(UUID userId, RateLimitAction action) {
        RateLimitConfig config = configRepository.findById(action)
                .orElseThrow(() -> new RuntimeException("Rate limit config not found"));

        Instant now = Instant.now();
        Optional<RateLimitTracker> trackerOpt = trackerRepository.findActiveWindow(userId, action, now);

        if (trackerOpt.isPresent()) {
            RateLimitTracker tracker = trackerOpt.get();
            int remaining = Math.max(0, config.getMaxCount() - tracker.getActionCount());
            boolean isExceeded = tracker.isLimitExceeded(config.getMaxCount());

            return RateLimitStatusDto.builder()
                    .actionType(action.name())
                    .currentCount(tracker.getActionCount())
                    .maxCount(config.getMaxCount())
                    .remainingCount(remaining)
                    .windowEnd(tracker.getWindowEnd())
                    .isLimitExceeded(isExceeded)
                    .message(isExceeded ? "Rate limit exceeded. Try again after window expires." :
                            String.format("%d actions remaining", remaining))
                    .build();
        } else {
            return RateLimitStatusDto.builder()
                    .actionType(action.name())
                    .currentCount(0)
                    .maxCount(config.getMaxCount())
                    .remainingCount(config.getMaxCount())
                    .windowEnd(null)
                    .isLimitExceeded(false)
                    .message("No active rate limit window")
                    .build();
        }
    }
}
