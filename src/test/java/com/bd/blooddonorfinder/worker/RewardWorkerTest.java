package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEngine;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardQueryService;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardLevel;
import net.javacrumbs.shedlock.core.LockAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RewardWorkerTest {

    @Mock
    private RewardEngine rewardEngine;
    @Mock
    private RewardQueryService rewardQueryService;
    @Mock
    private BadgeService badgeService;
    @Mock
    private NotificationService notificationService;
    @InjectMocks
    private RewardWorker worker;

    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final UUID donor = UUID.randomUUID();
    private final UUID requester = UUID.randomUUID();

    @BeforeEach
    void holdLock() {
        LockAssert.TestHelper.makeAllAssertsPass(true);
        when(rewardEngine.findDue(anyInt())).thenReturn(List.of(first, second));
    }

    @AfterEach
    void releaseLock() {
        LockAssert.TestHelper.makeAllAssertsPass(false);
    }

    @Test
    void pointsFromSeveralEvents_areOneMessage() {
        when(rewardEngine.process(first)).thenReturn(Map.of(requester, 10));
        when(rewardEngine.process(second)).thenReturn(Map.of(requester, 20, donor, 100));

        worker.givePoints();

        verify(notificationService).notify(requester, NotificationType.POINTS_EARNED, null, Map.of("points", 30));
        verify(notificationService).notify(donor, NotificationType.POINTS_EARNED, null, Map.of("points", 100));
        verifyNoMoreInteractions(notificationService);
    }

    @Test
    void newLevel_isNamedWithThePoints() {
        when(rewardEngine.process(first)).thenReturn(Map.of(donor, 100));
        when(rewardEngine.process(second)).thenReturn(Map.of());
        when(rewardQueryService.levelReachedWith(donor, 100)).thenReturn(Optional.of(RewardLevel.HELPER));

        worker.givePoints();

        verify(notificationService).notify(donor, NotificationType.POINTS_EARNED, null,
                Map.of("points", 100, "level", "Helper"));
    }

    @Test
    void newBadges_areOneMessageAndAFailedCheckDoesNotStopTheOthers() {
        when(badgeService.findDue(anyInt())).thenReturn(List.of(requester, donor));
        when(badgeService.update(requester)).thenThrow(new IllegalStateException("database is busy"));
        when(badgeService.update(donor)).thenReturn(List.of("First Donation", "Reliable"));

        worker.givePoints();

        verify(notificationService).notify(donor, NotificationType.BADGE_EARNED, null,
                Map.of("badges", "First Donation, Reliable", "count", 2));
        verifyNoMoreInteractions(notificationService);
    }

    @Test
    void failedEvent_isTriedAgainLaterAndDoesNotStopTheOthers() {
        IllegalStateException failure = new IllegalStateException("database is busy");
        when(rewardEngine.process(first)).thenThrow(failure);
        when(rewardEngine.process(second)).thenReturn(Map.of(donor, 100));
        when(notificationService.notify(any(), any(), any(), any())).thenThrow(new IllegalStateException("push is down"));

        worker.givePoints();

        verify(rewardEngine).recordFailure(first, failure);
        verify(notificationService).notify(donor, NotificationType.POINTS_EARNED, null, Map.of("points", 100));
    }
}
