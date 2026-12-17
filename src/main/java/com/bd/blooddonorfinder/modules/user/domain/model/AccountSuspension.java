package com.bd.blooddonorfinder.modules.user.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** One time an admin suspended an account. It stays after the suspension is lifted. */
@Entity
@Table(name = "account_suspension")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountSuspension {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    /** Shown to the person when they try to sign in. */
    @Column(nullable = false, length = 300)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "suspended_by", nullable = false, updatable = false)
    private User suspendedBy;

    @Column(name = "suspended_at", nullable = false)
    private Instant suspendedAt;

    /** For admins only. */
    @Column(name = "lift_reason", length = 300)
    private String liftReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lifted_by")
    private User liftedBy;

    @Column(name = "lifted_at")
    private Instant liftedAt;

    public static AccountSuspension start(User user, User admin, String reason) {
        AccountSuspension suspension = new AccountSuspension();
        suspension.user = user;
        suspension.suspendedBy = admin;
        suspension.reason = reason;
        suspension.suspendedAt = Instant.now();
        return suspension;
    }

    public void lift(User admin, String why) {
        this.liftedBy = admin;
        this.liftReason = why;
        this.liftedAt = Instant.now();
    }
}
