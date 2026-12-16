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

/** One version of a rule. The highest version counts, older ones explain old entries. */
@Entity
@Table(name = "reward_rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RewardCode code;

    @Column(name = "rule_version", nullable = false)
    private int version;

    @Column(nullable = false)
    private int points;

    @Column(name = "limit_minutes")
    private Integer limitMinutes;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public static RewardRule first(RewardCode code, int points, Integer limitMinutes) {
        RewardRule rule = new RewardRule();
        rule.code = code;
        rule.version = 1;
        rule.points = points;
        rule.limitMinutes = limitMinutes;
        rule.enabled = true;
        return rule;
    }

    public RewardRule next(int newPoints, Integer newLimitMinutes, boolean isEnabled, UUID adminId) {
        RewardRule rule = first(code, newPoints, newLimitMinutes);
        rule.version = version + 1;
        rule.enabled = isEnabled;
        rule.createdBy = adminId;
        return rule;
    }

    public boolean givesPoints() {
        return enabled && points > 0;
    }

    public boolean allows(Duration taken) {
        return limitMinutes != null && taken.compareTo(Duration.ofMinutes(limitMinutes)) <= 0;
    }
}
