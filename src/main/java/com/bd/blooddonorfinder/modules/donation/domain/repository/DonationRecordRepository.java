package com.bd.blooddonorfinder.modules.donation.domain.repository;

import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface DonationRecordRepository extends JpaRepository<DonationRecord, UUID> {

    /** Locks the donation, so that its two ratings are saved one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DonationRecord d WHERE d.id = :id")
    Optional<DonationRecord> findForUpdateById(@Param("id") UUID id);

    List<DonationRecord> findByDonorIdAndCreatedAtBefore(UUID donorId, LocalDateTime recordedBefore);

    @Query("SELECT MAX(d.donatedAt) FROM DonationRecord d WHERE d.donor.id = :donorId")
    Optional<Instant> findLatestDonatedAt(@Param("donorId") UUID donorId);

    /** Donors with more than one donation for the same requester, latest first. */
    @Query("""
           SELECT new com.bd.blooddonorfinder.modules.donation.domain.repository.RepeatedPair(
                  donor.id, CONCAT(donor.firstName, ' ', donor.lastName),
                  requester.id, CONCAT(requester.firstName, ' ', requester.lastName),
                  COUNT(d), MAX(d.donatedAt))
           FROM DonationRecord d JOIN d.donor donor JOIN d.requester requester
           WHERE d.donatedAt >= :since
           GROUP BY donor.id, donor.firstName, donor.lastName,
                    requester.id, requester.firstName, requester.lastName
           HAVING COUNT(d) > 1
           ORDER BY MAX(d.donatedAt) DESC
           """)
    List<RepeatedPair> findRepeatedPairs(@Param("since") Instant since, Pageable pageable);

    /** Donor's donation history, newest first (keyset via donatedAt cursor). */
    // Two variants instead of a nullable cursor parameter; see
    // DocumentRepository.findActiveFeed for the reason.
    @Query("""
           SELECT d FROM DonationRecord d
           WHERE d.donor.id = :donorId
           ORDER BY d.donatedAt DESC
           """)
    List<DonationRecord> findDonorHistory(@Param("donorId") UUID donorId,
                                          Pageable pageable);

    @Query("""
           SELECT d FROM DonationRecord d
           WHERE d.donor.id = :donorId
             AND d.donatedAt < :before
           ORDER BY d.donatedAt DESC
           """)
    List<DonationRecord> findDonorHistoryBefore(@Param("donorId") UUID donorId,
                                                @Param("before") Instant before,
                                                Pageable pageable);
}
