package com.bd.blooddonorfinder.shared.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Marker interface for all domain events in the system.
 * Domain events represent something that happened in the domain that domain experts care about.
 * <p>
 * All events should be:
 * - Immutable
 * - Named in past tense (e.g., UserRegistered, DonationCompleted)
 * - Published through Kafka using the outbox pattern
 * <p>
 * Example implementation:
 * <pre>
 * public record UserRegisteredEvent(
 *     UUID eventId,
 *     UUID userId,
 *     String email,
 *     Instant occurredAt
 * ) implements DomainEvent {}
 * </pre>
 */
public interface DomainEvent {

    /**
     * Unique identifier for this event instance.
     *
     * @return the event ID
     */
    UUID getEventId();

    /**
     * When this event occurred.
     *
     * @return the event timestamp
     */
    Instant getOccurredAt();

    /**
     * Type name for event routing (default: simple class name).
     *
     * @return the event type
     */
    default String getEventType() {
        return this.getClass().getSimpleName();
    }
}
