package com.bd.blooddonorfinder.worker;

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

    @Scheduled(fixedDelayString = "${app.reward.poll-interval:30s}")
    @SchedulerLock(name = "rewardWorker", lockAtLeastFor = "PT1S", lockAtMostFor = "PT10M")
    public void givePoints() {
        LockAssert.assertLocked();
        for (UUID eventId : rewardEngine.findDue(MAX_PER_RUN)) {
            try {
                rewardEngine.process(eventId);
            } catch (RuntimeException e) {
                log.warn("Reward event={} failed and is tried again later", eventId, e);
                rewardEngine.recordFailure(eventId, e);
            }
        }
    }
}
