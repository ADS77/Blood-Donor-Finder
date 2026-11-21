package com.bd.blooddonorfinder.modules.donation.domain.repository;

import com.bd.blooddonorfinder.modules.donation.domain.model.DonationEvidence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DonationEvidenceRepository extends JpaRepository<DonationEvidence, UUID> {

    List<DonationEvidence> findByDonationId(UUID donationId);

    List<DonationEvidence> findByUploaderId(UUID uploaderId);

    List<DonationEvidence> findByIsVerified(Boolean isVerified);

    List<DonationEvidence> findByDonationIdOrderByCreatedAtDesc(UUID donationId);
}
