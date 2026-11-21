package com.bd.blooddonorfinder.modules.donation.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "self_reported_donation")
@Getter
@Setter
@NoArgsConstructor
public class SelfReportedDonation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "donation_date", nullable = false)
    private LocalDate donationDate;

    @Column(name = "location", length = 500)
    private String location;

    @Column(name = "hospital_name", length = 255)
    private String hospitalName;

    @Column(name = "blood_group", length = 10)
    private String bloodGroup;

    @Column(name = "units", precision = 4, scale = 2)
    private BigDecimal units;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "verified", nullable = false)
    private Boolean verified = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by")
    private User verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
        if (verified == null) {
            verified = false;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void verify(User verifier) {
        this.verified = true;
        this.verifiedBy = verifier;
        this.verifiedAt = Instant.now();
    }
}
