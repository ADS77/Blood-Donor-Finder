package com.bd.blooddonorfinder.modules.request.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invitation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Invitation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private BloodRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "donor_id", nullable = false)
    private User donor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "invitation_status")
    private InvitationStatus status = InvitationStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    private String message;

    @Column(name = "decline_reason", columnDefinition = "TEXT")
    private String declineReason;

    @Column(name = "invited_at", nullable = false)
    private Instant invitedAt = Instant.now();

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Version
    @Column(name = "version")
    @JsonIgnore
    private Long version;

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void accept() {
        this.status = InvitationStatus.ACCEPTED;
        this.respondedAt = Instant.now();
    }

    public void decline(String reason) {
        this.status = InvitationStatus.DECLINED;
        this.declineReason = reason;
        this.respondedAt = Instant.now();
    }

    public void withdraw() {
        this.status = InvitationStatus.WITHDRAWN;
    }

    public void expire() {
        this.status = InvitationStatus.EXPIRED;
    }

    /** Sends an invitation again that was withdrawn or ran out before the donor answered. */
    public void reopen(String newMessage, Instant newExpiresAt) {
        this.status = InvitationStatus.PENDING;
        this.message = newMessage;
        this.invitedAt = Instant.now();
        this.expiresAt = newExpiresAt;
        this.respondedAt = null;
    }

    /** Withdrawn or expired: the donor never said no, so they may be invited again. */
    public boolean isReopenable() {
        return this.status == InvitationStatus.WITHDRAWN || this.status == InvitationStatus.EXPIRED;
    }

    public boolean isPending() {
        return this.status == InvitationStatus.PENDING;
    }

    public boolean isExpired() {
        return this.expiresAt != null && Instant.now().isAfter(this.expiresAt);
    }

    /**
     * JPA entity equality based on identifier only.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Invitation that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
