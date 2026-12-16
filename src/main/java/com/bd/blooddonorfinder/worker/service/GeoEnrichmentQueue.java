package com.bd.blooddonorfinder.worker.service;

import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Looks a town up right after it was saved, so people do not wait for the next
 * run of the worker. Best effort: whatever does not fit in the queue, or is
 * still in it at shutdown, stays PENDING and the worker picks it up.
 */
@Component
@Slf4j
public class GeoEnrichmentQueue {

    /** The public map service allows one request a second. */
    public static final long PAUSE_MS = 1100;
    private static final int CAPACITY = 100;

    private final GeoEnrichmentService geoEnrichmentService;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(CAPACITY),
            task -> new Thread(task, "GeoEnrichmentQueue"),
            (task, pool) -> log.info("Lookup queue is full, the worker will do it"));

    public GeoEnrichmentQueue(GeoEnrichmentService geoEnrichmentService) {
        this.geoEnrichmentService = geoEnrichmentService;
    }

    /** Safe inside a transaction: the lookup starts once the account is really saved. */
    public void enrichSoon(UUID userId) {
        AfterCommit.run(() -> executor.execute(() -> enrichThenPause(userId)));
    }

    private void enrichThenPause(UUID userId) {
        try {
            geoEnrichmentService.enrich(userId);
        } catch (RuntimeException e) {
            log.error("Lookup failed, the worker will try again: userId={}", userId, e);
        }
        try {
            Thread.sleep(PAUSE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
