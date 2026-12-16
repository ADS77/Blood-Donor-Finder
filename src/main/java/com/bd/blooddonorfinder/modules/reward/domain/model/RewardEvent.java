package com.bd.blooddonorfinder.modules.reward.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** One action waiting to be turned into points. Saved with the action, so none gets lost. */
@Entity
@Table(name = "reward_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardEvent {

    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RewardEventType type;

    @Column(name = "source_id", nullable = false)
    private UUID sourceId;

    /** When the person could first act; only for events where speed counts. */
    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt = Instant.now();

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    public static RewardEvent of(RewardEventType type, UUID sourceId, Instant startedAt) {
        RewardEvent event = new RewardEvent();
        event.type = type;
        event.sourceId = sourceId;
        event.startedAt = startedAt;
        return event;
    }

    public boolean isProcessed() {
        return processedAt != null;
    }

    public void markProcessed() {
        this.processedAt = Instant.now();
    }

    /** Waits twice as long after every failure. */
    public void retryLater(String error) {
        this.attempts++;
        this.nextAttemptAt = Instant.now().plus(Duration.ofMinutes(1L << attempts));
        this.lastError = error.substring(0, Math.min(error.length(), MAX_ERROR_LENGTH));
    }
}
