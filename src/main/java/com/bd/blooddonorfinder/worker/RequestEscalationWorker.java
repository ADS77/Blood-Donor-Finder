package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Urgent-request escalation (P0 product loop):
 *
 * <ol>
 *   <li><b>Expiry</b> — PENDING requests past their urgency TTL become EXPIRED,
 *       each in its own transaction, with everyone involved notified.</li>
 *   <li><b>Alerts</b> — every request is announced to nearby donors as soon
 *       as it exists. Unanswered URGENT/CRITICAL requests are announced again
 *       on a widening radius, see {@link DonorAlertBroadcaster}.</li>
 * </ol>
 *
 * Escalation cadence comes from {@code app.escalation.interval-minutes.<urgency>}.
 * ShedLock guarantees a single sweeper; the level check makes replays harmless.
 */
@Component
@Slf4j
public class RequestEscalationWorker {

    private static final int MAX_ESCALATIONS = 4;
    private static final int ROUTINE_ALERTS = 1;

    private final BloodRequestRepository bloodRequestRepository;
    private final BloodRequestService bloodRequestService;
    private final DonorAlertBroadcaster donorAlertBroadcaster;

    @Value("${app.escalation.interval-minutes.urgent:60}")
    private long urgentIntervalMinutes;

    @Value("${app.escalation.interval-minutes.critical:15}")
    private long criticalIntervalMinutes;

    @Value("${app.escalation.batch-size:50}")
    private int batchSize;

    @Value("${app.request.expiry.max-per-run:500}")
    private int maxExpiredPerRun;

    public RequestEscalationWorker(BloodRequestRepository bloodRequestRepository,
                                   BloodRequestService bloodRequestService,
                                   DonorAlertBroadcaster donorAlertBroadcaster) {
        this.bloodRequestRepository = bloodRequestRepository;
        this.bloodRequestService = bloodRequestService;
        this.donorAlertBroadcaster = donorAlertBroadcaster;
    }

    @Scheduled(cron = "${app.escalation.cron:0 * * * * *}")
    @SchedulerLock(name = "requestEscalationWorker", lockAtLeastFor = "PT30S", lockAtMostFor = "PT5M")
    public void sweep() {
        LockAssert.assertLocked();

        expireStaleRequests();
        alertDonors();
    }

    private void expireStaleRequests() {
        List<UUID> staleIds = bloodRequestRepository.findExpiredRequestIds(
                LocalDateTime.now(), PageRequest.of(0, maxExpiredPerRun));
        int expired = 0;
        for (UUID requestId : staleIds) {
            try {
                if (bloodRequestService.expireRequest(requestId)) {
                    expired++;
                }
            } catch (Exception e) {
                log.error("Expiry failed for request={}: {}", requestId, e.getMessage(), e);
            }
        }
        if (expired > 0) {
            log.info("Expired {} blood request(s) past their TTL", expired);
        }
    }

    private void alertDonors() {
        LocalDateTime now = LocalDateTime.now();
        alertDonors(RequestUrgency.CRITICAL, now.minusMinutes(criticalIntervalMinutes), MAX_ESCALATIONS);
        alertDonors(RequestUrgency.URGENT, now.minusMinutes(urgentIntervalMinutes), MAX_ESCALATIONS);
        alertDonors(RequestUrgency.ROUTINE, now, ROUTINE_ALERTS);
    }

    private void alertDonors(RequestUrgency urgency, LocalDateTime cutoff, int maxAlerts) {
        List<BloodRequest> candidates = bloodRequestRepository.findEscalationCandidates(
                urgency, cutoff, maxAlerts, PageRequest.of(0, batchSize));
        for (BloodRequest request : candidates) {
            try {
                donorAlertBroadcaster.broadcast(request);
            } catch (Exception e) {
                log.error("Escalation failed for request={}: {}", request.getId(), e.getMessage(), e);
            }
        }
    }
}
