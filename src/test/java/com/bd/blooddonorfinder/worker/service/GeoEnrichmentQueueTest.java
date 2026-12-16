package com.bd.blooddonorfinder.worker.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

class GeoEnrichmentQueueTest {

    private final GeoEnrichmentService service = mock(GeoEnrichmentService.class);
    private final GeoEnrichmentQueue queue = new GeoEnrichmentQueue(service);

    @AfterEach
    void stop() {
        queue.stop();
    }

    @Test
    void lookup_startsOnlyOnceTheAccountIsSaved() {
        UUID userId = UUID.randomUUID();
        TransactionSynchronizationManager.initSynchronization();
        try {
            queue.enrichSoon(userId);
            verify(service, after(100).never()).enrich(userId);

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(service, timeout(2000)).enrich(userId);
    }

    @Test
    void fullQueue_neverFailsTheCaller() {
        for (int i = 0; i < 200; i++) {
            queue.enrichSoon(UUID.randomUUID());
        }
        queue.stop();
        UUID late = UUID.randomUUID();
        queue.enrichSoon(late);

        verify(service, never()).enrich(late);
    }
}
