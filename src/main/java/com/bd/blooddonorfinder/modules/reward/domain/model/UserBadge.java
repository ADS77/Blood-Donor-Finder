package com.bd.blooddonorfinder.modules.reward.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "user_badge")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserBadge {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "badge_type", nullable = false)
    private BadgeType badgeType;

    @Column(name = "awarded_reason", columnDefinition = "TEXT")
    private String awardedReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_data", columnDefinition = "jsonb")
    private Map<String, Object> evidenceData;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "awarded_by")
    private User awardedBy;

    @Column(name = "awarded_at", nullable = false)
    private Instant awardedAt = Instant.now();

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by")
    private User revokedBy;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_reason", columnDefinition = "TEXT")
    private String revokedReason;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    @Column(name = "is_public", nullable = false)
    private Boolean isPublic = true;

    public void revoke(User admin, String reason) {
        this.isActive = false;
        this.revokedBy = admin;
        this.revokedAt = Instant.now();
        this.revokedReason = reason;
    }

    /** The person meets the conditions again. */
    public void restore() {
        this.isActive = true;
        this.awardedAt = Instant.now();
        this.revokedBy = null;
        this.revokedAt = null;
        this.revokedReason = null;
    }

    public static UserBadge award(User user, BadgeType badgeType, String reason, User awardedBy) {
        UserBadge badge = new UserBadge();
        badge.setUser(user);
        badge.setBadgeType(badgeType);
        badge.setAwardedReason(reason);
        badge.setAwardedBy(awardedBy);
        return badge;
    }
}
