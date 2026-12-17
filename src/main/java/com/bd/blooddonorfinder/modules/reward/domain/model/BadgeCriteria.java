package com.bd.blooddonorfinder.modules.reward.domain.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "badge_criteria")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BadgeCriteria {
    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "badge_type")
    private BadgeType badgeType;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(name = "display_name_bn", length = 100)
    private String displayNameBn;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "description_bn", columnDefinition = "TEXT")
    private String descriptionBn;

    @Column(name = "icon_url", length = 500)
    private String iconUrl;

    @Column(name = "color_hex", length = 7)
    private String colorHex;

    @Column(name = "is_auto_awarded", nullable = false)
    private Boolean isAutoAwarded = false;

    @Column(name = "min_donations")
    private Integer minDonations;

    @Column(name = "min_acceptance_rate", precision = 5, scale = 2)
    private BigDecimal minAcceptanceRate;

    @Column(name = "max_avg_response_hours")
    private Integer maxAvgResponseHours;

    @Column(name = "min_completed_requests")
    private Integer minCompletedRequests;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
