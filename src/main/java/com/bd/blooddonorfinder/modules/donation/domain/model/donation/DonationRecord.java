package com.bd.blooddonorfinder.modules.donation.domain.model.donation;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Record of one completed blood donation — written exactly once,
 * on requester approval (unique per blood request and donor). Powers the donor's
 * donation history and is the audit trail behind the counters on app_user. Only
 * the rating is added later, see {@link DonationRating}.
 */
@Entity
@Table(
    name = "donation_record",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_donation_record_request_donor",
        columnNames = {"blood_request_id", "donor_id"}
    )
)
@Getter
@Setter
@NoArgsConstructor
public class DonationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "blood_request_id", nullable = false)
    private BloodRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donor_id", nullable = false)
    private User donor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_group", nullable = false, length = 20)
    private BloodGroup bloodGroup;

    @Column(name = "donated_at", nullable = false)
    private Instant donatedAt;

    /** Null for donations recorded before this was kept. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DonationConfirmation confirmation;

    /** The requester's 1–5 stars, once the donor may see them; null until then. */
    @Column
    private Integer rating;

    @Column(length = 500)
    private String review;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
