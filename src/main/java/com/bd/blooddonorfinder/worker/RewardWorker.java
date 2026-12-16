package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import java.util.Map;
import java.util.HashMap;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Gives the points for recent actions, shortly after they happened. */
@Component
@RequiredArgsConstructor
@Slf4j
public class RewardWorker {

    private static final int MAX_PER_RUN = 200;

    private final RewardEngine rewardEngine;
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
        earned.forEach(this::tell);
    }

    /** The points are saved already, so a failed message changes nothing about them. */
    private void tell(UUID userId, int points) {
        try {
            notificationService.notify(userId, NotificationType.POINTS_EARNED, null, Map.of("points", points));
        } catch (RuntimeException e) {
            log.warn("User={} was not told about {} point(s)", userId, points, e);
        }
    }
}
