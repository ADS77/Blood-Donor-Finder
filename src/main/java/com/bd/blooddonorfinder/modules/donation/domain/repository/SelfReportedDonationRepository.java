package com.bd.blooddonorfinder.modules.donation.domain.repository;

import com.bd.blooddonorfinder.modules.donation.domain.model.SelfReportedDonation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SelfReportedDonationRepository extends JpaRepository<SelfReportedDonation, UUID> {

    List<SelfReportedDonation> findByUserIdOrderByDonationDateDesc(UUID userId);

    @Query("SELECT srd FROM SelfReportedDonation srd WHERE srd.user.id = :userId " +
           "AND srd.verified = true ORDER BY srd.donationDate DESC")
    List<SelfReportedDonation> findVerifiedByUserId(@Param("userId") UUID userId);

    @Query("SELECT COUNT(srd) FROM SelfReportedDonation srd WHERE srd.user.id = :userId")
    long countByUserId(@Param("userId") UUID userId);

    @Query("SELECT COUNT(srd) FROM SelfReportedDonation srd WHERE srd.user.id = :userId " +
           "AND srd.verified = true")
    long countVerifiedByUserId(@Param("userId") UUID userId);
}
