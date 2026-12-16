package com.bd.blooddonorfinder.modules.trust.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rate_limit_tracker")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RateLimitTracker {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false)
    private RateLimitAction actionType;

    @Column(name = "action_count", nullable = false)
    private Integer actionCount = 1;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Column(name = "last_action_at", nullable = false)
    private Instant lastActionAt = Instant.now();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public void incrementCount(int amount) {
        this.actionCount += amount;
        this.lastActionAt = Instant.now();
    }

    public boolean isWindowExpired() {
        return Instant.now().isAfter(windowEnd);
    }

    public boolean isLimitExceeded(int maxCount) {
        return this.actionCount >= maxCount && !isWindowExpired();
    }
}
