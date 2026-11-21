package com.bd.blooddonorfinder.modules.trust.domain.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "rate_limit_config")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RateLimitConfig {
    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "action_type")
    private RateLimitAction actionType;

    @Column(name = "max_count", nullable = false)
    private Integer maxCount;

    @Column(name = "window_minutes", nullable = false)
    private Integer windowMinutes;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "is_enabled", nullable = false)
    private Boolean isEnabled = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
