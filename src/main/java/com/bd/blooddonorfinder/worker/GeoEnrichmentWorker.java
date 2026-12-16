package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.worker.service.GeoEnrichmentQueue;
import com.bd.blooddonorfinder.worker.service.GeoEnrichmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Safety net for {@link GeoEnrichmentQueue}, which normally looks a town up
 * within seconds. This only sees what the queue missed or could not find, so
 * it does not need to run often.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GeoEnrichmentWorker {

    private static final int BATCH_SIZE = 20;

    private final GeoEnrichmentService geoEnrichmentService;

    @Scheduled(fixedDelayString = "${geo.enrichment.poll-interval:10m}")
    @SchedulerLock(name = "geoEnrichmentWorker", lockAtLeastFor = "PT10S", lockAtMostFor = "PT5M")
    public void processPendingGeoEnrichment() {
        LockAssert.assertLocked();
        List<UUID> due = geoEnrichmentService.findDue(BATCH_SIZE);
        if (due.isEmpty()) {
            return;
        }
        log.info("Looking up coordinates for {} accounts", due.size());
        for (UUID userId : due) {
            try {
                geoEnrichmentService.enrich(userId);
                Thread.sleep(GeoEnrichmentQueue.PAUSE_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                log.error("Coordinate lookup failed: userId={}", userId, e);
            }
        }
    }
}
