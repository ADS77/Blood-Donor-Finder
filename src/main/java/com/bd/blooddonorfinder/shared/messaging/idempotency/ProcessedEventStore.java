package com.bd.blooddonorfinder.shared.messaging.idempotency;

public interface ProcessedEventStore {

    boolean markProcessedIfAbsent(String eventId, String topicName, String aggregateId);

    boolean isProcessed(String eventId);

    void compensate(String eventId);
}
