package com.bd.blooddonorfinder.modules.request.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Tracks individual donor acceptances for a blood request.
 *
 * Each donor can accept at most 1 unit per request. A request is considered
 * fully met when ACTIVE plus DONATED acceptances reach requiredQuantity.
 *
 * Status flow:
 * ACTIVE → DONATED (requester approves the donor's completion)
 * ACTIVE → WITHDRAWN (donor withdraws before donation)
 * DONATED → (stays DONATED - recorded in donation_record)
 */
@Entity
@Table(
    name = "donor_acceptance",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_donor_acceptance_request_donor",
        columnNames = {"request_id", "donor_id"}
    )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DonorAcceptance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private BloodRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "donor_id", nullable = false)
    private User donor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AcceptanceStatus status = AcceptanceStatus.ACTIVE;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    /** When the donor marked this donation as complete. */
    @Column(name = "donated_at")
    private Instant donatedAt;

    /** When the donor withdrew their acceptance. */
    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "withdrawal_reason", length = 500)
    private String withdrawalReason;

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

    /**
     * Create a new acceptance for a donor.
     */
    public static DonorAcceptance create(BloodRequest request, User donor) {
        DonorAcceptance acceptance = new DonorAcceptance();
        acceptance.setRequest(request);
        acceptance.setDonor(donor);
        acceptance.setStatus(AcceptanceStatus.ACTIVE);
        acceptance.setAcceptedAt(Instant.now());
        return acceptance;
    }

    /**
     * Withdraw this acceptance (donor can no longer donate).
     */
    public void withdraw(String reason) {
        this.status = AcceptanceStatus.WITHDRAWN;
        this.withdrawnAt = Instant.now();
        this.withdrawalReason = reason;
    }

    /**
     * Mark this acceptance as donated.
     */
    public void markDonated(Instant donatedAt) {
        this.status = AcceptanceStatus.DONATED;
        this.donatedAt = donatedAt;
    }

    public boolean isActive() {
        return this.status == AcceptanceStatus.ACTIVE;
    }

    public boolean isDonated() {
        return this.status == AcceptanceStatus.DONATED;
    }

    public boolean isWithdrawn() {
        return this.status == AcceptanceStatus.WITHDRAWN;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DonorAcceptance that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
