package com.bd.blooddonorfinder.modules.donation.domain.repository;

import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRating;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface DonationRatingRepository extends JpaRepository<DonationRating, UUID> {

    List<DonationRating> findByDonationId(UUID donationId);

    @Query("SELECT r.donation.id FROM DonationRating r WHERE r.rater.id = :raterId AND r.donation.id IN :donationIds")
    Set<UUID> findRatedDonationIds(@Param("raterId") UUID raterId, @Param("donationIds") Collection<UUID> donationIds);

    /** Donations with a hidden rating that nobody can answer any more. */
    @Query("""
           SELECT DISTINCT r.donation.id FROM DonationRating r
           WHERE r.revealedAt IS NULL AND r.donation.createdAt < :recordedBefore
           """)
    List<UUID> findDonationIdsDueForReveal(@Param("recordedBefore") LocalDateTime recordedBefore, Pageable pageable);
}
