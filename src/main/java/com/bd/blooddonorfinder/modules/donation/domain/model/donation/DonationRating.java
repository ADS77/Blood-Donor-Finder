package com.bd.blooddonorfinder.modules.donation.domain.model.donation;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** What the donor or the requester thinks of the other one after a donation. */
@Entity
@Table(name = "donation_rating",
        uniqueConstraints = @UniqueConstraint(name = "uk_donation_rating_once", columnNames = {"donation_id", "rater_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DonationRating {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donation_id", nullable = false)
    private DonationRecord donation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rater_id", nullable = false)
    private User rater;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ratee_id", nullable = false)
    private User ratee;

    @Column(nullable = false)
    private int stars;

    @Column(length = 500)
    private String comment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Null while only the rater may know about it. */
    @Column(name = "revealed_at")
    private Instant revealedAt;

    public static DonationRating byRequester(DonationRecord donation, int stars, String comment) {
        return of(donation, donation.getRequester(), donation.getDonor(), stars, comment);
    }

    public static DonationRating byDonor(DonationRecord donation, int stars, String comment) {
        return of(donation, donation.getDonor(), donation.getRequester(), stars, comment);
    }

    private static DonationRating of(DonationRecord donation, User rater, User ratee, int stars, String comment) {
        DonationRating rating = new DonationRating();
        rating.donation = donation;
        rating.rater = rater;
        rating.ratee = ratee;
        rating.stars = stars;
        rating.comment = comment;
        return rating;
    }

    public void reveal(Instant now) {
        this.revealedAt = now;
    }

    public boolean isHidden() {
        return revealedAt == null;
    }

    public boolean isAboutTheDonor() {
        return ratee.getId().equals(donation.getDonor().getId());
    }
}
