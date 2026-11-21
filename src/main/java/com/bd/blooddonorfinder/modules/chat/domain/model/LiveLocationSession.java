package com.bd.blooddonorfinder.modules.chat.domain.model;

import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "live_location_session")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LiveLocationSession {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_id", nullable = false)
    private Chat chat;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "update_interval_seconds", nullable = false)
    private Integer updateIntervalSeconds = 5;

    @Column(name = "last_latitude", precision = 10, scale = 8)
    private BigDecimal lastLatitude;

    @Column(name = "last_longitude", precision = 11, scale = 8)
    private BigDecimal lastLongitude;

    @Column(name = "last_updated_at")
    private Instant lastUpdatedAt;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "stopped_at")
    private Instant stoppedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public void updateLocation(BigDecimal latitude, BigDecimal longitude) {
        this.lastLatitude = latitude;
        this.lastLongitude = longitude;
        this.lastUpdatedAt = Instant.now();
    }

    public void stop() {
        this.isActive = false;
        this.stoppedAt = Instant.now();
    }
}
