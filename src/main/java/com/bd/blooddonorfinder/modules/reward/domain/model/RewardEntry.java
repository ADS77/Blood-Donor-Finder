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
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/** Points one person received for one thing. Only written by {@code RewardEntryRepository}. */
@Entity
@Immutable
@Table(name = "reward_entry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RewardCode code;

    /** The donation, rating, request or user the points are for, or the entry that was reversed. */
    @Column(name = "source_id", nullable = false)
    private UUID sourceId;

    @Column(nullable = false)
    private int points;

    @Column(name = "rule_version", nullable = false)
    private int ruleVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Why an admin changed the points; null for everything the rules gave. */
    @Column(length = 300)
    private String note;

    /** The admin who changed the points. */
    @Column(name = "created_by")
    private UUID createdBy;
}
