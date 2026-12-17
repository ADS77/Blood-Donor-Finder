package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEngine;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Gives the points and badges for recent actions, shortly after they happened. */
@Component
@RequiredArgsConstructor
@Slf4j
public class RewardWorker {

    private static final int MAX_PER_RUN = 200;

    private final RewardEngine rewardEngine;
    private final RewardQueryService rewardQueryService;
    private final BadgeService badgeService;
    private final NotificationService notificationService;

    @Scheduled(fixedDelayString = "${app.reward.poll-interval:30s}")
    @SchedulerLock(name = "rewardWorker", lockAtLeastFor = "PT1S", lockAtMostFor = "PT10M")
    public void givePoints() {
        LockAssert.assertLocked();
        // One action often causes several events, but should be one message
        Map<UUID, Integer> earned = new HashMap<>();
        for (UUID eventId : rewardEngine.findDue(MAX_PER_RUN)) {
            try {
                rewardEngine.process(eventId).forEach((userId, points) -> earned.merge(userId, points, Integer::sum));
            } catch (RuntimeException e) {
                log.warn("Reward event={} failed and is tried again later", eventId, e);
                rewardEngine.recordFailure(eventId, e);
            }
        }
        earned.forEach(this::tellAboutPoints);
        badgeService.findDue(MAX_PER_RUN).forEach(this::giveBadges);
    }

    /** A failed check stays due and is repeated with the next run. */
    private void giveBadges(UUID userId) {
        try {
            List<String> titles = badgeService.update(userId);
            if (!titles.isEmpty()) {
                tell(userId, NotificationType.BADGE_EARNED,
                        Map.of("badges", String.join(", ", titles), "count", titles.size()));
            }
        } catch (RuntimeException e) {
            log.warn("The badges of user={} were not checked and are tried again", userId, e);
        }
    }

    private void tellAboutPoints(UUID userId, int points) {
        Map<String, Object> payload = new HashMap<>(Map.of("points", points));
        rewardQueryService.levelReachedWith(userId, points).ifPresent(level -> payload.put("level", level.getTitle()));
        tell(userId, NotificationType.POINTS_EARNED, payload);
    }

    /** Everything is saved already, so a failed message changes nothing about it. */
    private void tell(UUID userId, NotificationType type, Map<String, Object> payload) {
        try {
            notificationService.notify(userId, type, null, payload);
        } catch (RuntimeException e) {
            log.warn("User={} was not told about {}", userId, type, e);
        }
    }
}
