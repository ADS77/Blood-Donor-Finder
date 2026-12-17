package com.bd.blooddonorfinder.modules.request.domain.model;

import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name = "blood_request")
public class BloodRequest implements Serializable {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requester_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private User requester;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_group", nullable = false)
    private BloodGroup bloodGroup;

    @Column(name = "message", length = 1000)
    private String message;

    @Column(name = "hospital_name", length = 200)
    private String hospitalName;

    /** Private: only the requester and donors who accepted may see it. */
    @Column(name = "patient_name", length = 100)
    private String patientName;

    /** Ward/floor directions, private like the patient name. */
    @Column(name = "instructions", length = 300)
    private String instructions;

    @Column(name = "request_time", nullable = false)
    private LocalDateTime requestTime;

    @Embedded
    private GeoLocation geoLocation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private RequestStatus status;

    @Column(name = "required_quantity")
    private Integer requiredQuantity;

    /**
     * @deprecated Use {@link #acceptances} to find out who accepted.
     * Points to the donor whose completion is under review, or otherwise to the
     * earliest donor who has accepted and not donated yet.
     */
    @Deprecated
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "accepted_donor_id")
    private User acceptedDonor;

    @Deprecated
    private Instant acceptedAt;

    // ── multi-donor acceptance tracking ───────────────────────────────────
    /**
     * All donor acceptances for this request. Each donor can accept at most
     * 1 unit. The request remains PENDING until activeAcceptedCount >= requiredQuantity.
     */
    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DonorAcceptance> acceptances = new ArrayList<>();

    /**
     * Units covered: ACTIVE plus DONATED acceptances. Drops only on withdrawal.
     * Computed field for efficient queries - updated on each acceptance change.
     */
    @Column(name = "active_accepted_count", nullable = false)
    private int activeAcceptedCount = 0;

    // ── donation completion flow (V38) ────────────────────────────────
    /** When the donor says the donation happened (set on mark-complete). */
    @Column(name = "donated_at")
    private Instant donatedAt;

    /** When the donor hit the complete endpoint. */
    @Column(name = "completion_requested_at")
    private Instant completionRequestedAt;

    @Column(name = "completion_notes", length = 500)
    private String completionNotes;

    /** When the requester approved the donation. */
    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "disputed_at")
    private Instant disputedAt;

    @Column(name = "dispute_reason", length = 500)
    private String disputeReason;

    /** Admin resolution note recorded when a dispute is adjudicated (V40). */
    @Column(name = "admin_note", length = 500)
    private String adminNote;

    // ── urgency + escalation (V41) ─────────────────────────────────────
    @Enumerated(EnumType.STRING)
    @Column(name = "urgency", nullable = false, length = 20)
    private RequestUrgency urgency = RequestUrgency.ROUTINE;

    /** When the blood is needed; empty on requests made before this was stored. */
    @Column(name = "needed_by")
    private Instant neededBy;

    /** Auto-expiry deadline; set from the urgency's TTL at creation. */
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    /** How many times the alert has been re-broadcast to a wider radius. */
    @Column(name = "escalation_level", nullable = false)
    private int escalationLevel = 0;

    @Column(name = "last_escalated_at")
    private LocalDateTime lastEscalatedAt;

    /** Donor ids already alerted for this request (dedupe across escalations). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "alerted_user_ids", columnDefinition = "jsonb")
    private List<String> alertedUserIds = new ArrayList<>();

    @Version
    @Column(name = "version")
    @JsonIgnore
    private Long version;

    @PrePersist
    protected void onCreate() {
        if (requestTime == null) {
            requestTime = LocalDateTime.now();
        }
        if (status == null) {
            status = RequestStatus.PENDING;
        }
    }

    // ── multi-donor acceptance helpers ────────────────────────────────────

    /**
     * Check if the request still needs more donors.
     * Returns true if activeAcceptedCount < requiredQuantity.
     */
    public boolean needsMoreDonors() {
        int required = requiredQuantity != null ? requiredQuantity : 1;
        return activeAcceptedCount < required;
    }

    /**
     * Whether donors can still join. Reviewing one donor's donation does not
     * stop the search for the units that have no donor yet.
     */
    public boolean isAcceptingDonors() {
        boolean searching = status == RequestStatus.PENDING
                || status == RequestStatus.PENDING_APPROVAL || status == RequestStatus.DISPUTED;
        return searching && needsMoreDonors();
    }

    /**
     * Get remaining units needed.
     */
    public int getRemainingUnits() {
        int required = requiredQuantity != null ? requiredQuantity : 1;
        return Math.max(0, required - activeAcceptedCount);
    }

    /**
     * Check if request is fully met (has enough donors).
     */
    public boolean isFullyMet() {
        return !needsMoreDonors();
    }

    /**
     * Add a donor acceptance. Updates the counter.
     */
    public void addAcceptance(DonorAcceptance acceptance) {
        acceptances.add(acceptance);
        acceptance.setRequest(this);
        if (acceptance.isActive()) {
            activeAcceptedCount++;
        }
        // For backward compatibility, set acceptedDonor to first donor
        if (acceptedDonor == null) {
            acceptedDonor = acceptance.getDonor();
            acceptedAt = acceptance.getAcceptedAt();
        }
    }

    /**
     * Decrement the active count when a donor withdraws.
     */
    public void decrementActiveCount() {
        if (activeAcceptedCount > 0) {
            activeAcceptedCount--;
        }
    }

    /** Whether this donor accepted the request and has not withdrawn. */
    public boolean hasDonor(UUID donorId) {
        if (donorId == null) {
            return false;
        }
        if (acceptedDonor != null && donorId.equals(acceptedDonor.getId())) {
            return true;
        }
        return acceptances.stream()
                .anyMatch(a -> !a.isWithdrawn() && donorId.equals(a.getDonor().getId()));
    }

    /**
     * Frees the unit of a donor whose acceptance was just withdrawn, and hands
     * {@link #acceptedDonor} over if it pointed at them.
     */
    public void releaseDonor(DonorAcceptance withdrawn) {
        decrementActiveCount();
        if (acceptedDonor != null && acceptedDonor.getId().equals(withdrawn.getDonor().getId())) {
            assignNextDonor();
        }
    }

    /** Puts this donor's completion under review: PENDING or ACCEPTED → PENDING_APPROVAL. */
    public void claimCompletion(User donor, Instant donatedAt, String notes, Instant now) {
        this.acceptedDonor = donor;
        this.donatedAt = donatedAt;
        this.completionNotes = notes;
        this.completionRequestedAt = now;
        this.status = RequestStatus.PENDING_APPROVAL;
    }

    /** Requester contests the completion under review: PENDING_APPROVAL → DISPUTED. */
    public void disputeCompletion(String reason, Instant now) {
        this.disputeReason = reason;
        this.disputedAt = now;
        this.status = RequestStatus.DISPUTED;
    }

    /**
     * Settles the approved completion of {@link #acceptedDonor}. The request is
     * FULFILLED once every unit is donated; until then it reopens for the rest.
     */
    public void settleCompletion(Instant now) {
        acceptances.stream()
                .filter(a -> a.isActive() && a.getDonor().getId().equals(acceptedDonor.getId()))
                .findFirst()
                .ifPresent(a -> a.markDonated(donatedAt));

        long donatedUnits = acceptances.stream().filter(DonorAcceptance::isDonated).count();
        int required = requiredQuantity != null ? requiredQuantity : 1;
        // Requests accepted before V76 have no acceptance rows and a single donor.
        if (acceptances.isEmpty() || donatedUnits >= required) {
            status = RequestStatus.FULFILLED;
            completedAt = now;
            return;
        }
        reopenForRemainingDonors();
    }

    public boolean needsSeveralDonors() {
        return requiredQuantity != null && requiredQuantity > 1;
    }

    /** Clears the reviewed completion so the next donor can submit theirs. */
    public void reopenForRemainingDonors() {
        donatedAt = null;
        completionNotes = null;
        completionRequestedAt = null;
        disputedAt = null;
        disputeReason = null;
        assignNextDonor();
        status = needsMoreDonors() ? RequestStatus.PENDING : RequestStatus.ACCEPTED;
    }

    private void assignNextDonor() {
        DonorAcceptance next = acceptances.stream()
                .filter(DonorAcceptance::isActive)
                .min(Comparator.comparing(DonorAcceptance::getAcceptedAt))
                .orElse(null);
        acceptedDonor = next != null ? next.getDonor() : null;
        acceptedAt = next != null ? next.getAcceptedAt() : null;
    }

    /** Donors who accepted and have neither donated nor withdrawn. */
    public List<User> getDonorsAwaitingDonation() {
        // Requests accepted before V76 have no acceptance rows and a single donor.
        if (acceptances.isEmpty()) {
            return acceptedDonor != null ? List.of(acceptedDonor) : List.of();
        }
        return getActiveAcceptances().stream().map(DonorAcceptance::getDonor).toList();
    }

    /**
     * Get active acceptances only.
     */
    public List<DonorAcceptance> getActiveAcceptances() {
        return acceptances.stream()
                .filter(DonorAcceptance::isActive)
                .toList();
    }

    /**
     * JPA entity equality based on identifier only.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BloodRequest that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
