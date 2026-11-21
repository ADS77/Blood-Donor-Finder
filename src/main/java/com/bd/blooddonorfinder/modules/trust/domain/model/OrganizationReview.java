package com.bd.blooddonorfinder.modules.trust.domain.model;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "organization_review")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationReview {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private User reviewer;

    @Column(nullable = false)
    private Integer rating;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(name = "is_verified_visit", nullable = false)
    private Boolean isVerifiedVisit = false;

    @Column(name = "helpful_count", nullable = false)
    private Integer helpfulCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void markHelpful() {
        this.helpfulCount++;
    }

    public static OrganizationReview of(Organization org, User reviewer, int rating, String comment) {
        OrganizationReview review = new OrganizationReview();
        review.setOrganization(org);
        review.setReviewer(reviewer);
        review.setRating(rating);
        review.setComment(comment);
        return review;
    }
}
