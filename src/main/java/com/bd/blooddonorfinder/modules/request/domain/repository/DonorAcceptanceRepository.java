package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import java.util.Set;
import java.util.Collection;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DonorAcceptanceRepository extends JpaRepository<DonorAcceptance, UUID> {

    /**
     * Find an acceptance by request and donor.
     */
    Optional<DonorAcceptance> findByRequestIdAndDonorId(UUID requestId, UUID donorId);

    /**
     * Check if a donor already has an acceptance for a request (any status).
     */
    boolean existsByRequestIdAndDonorId(UUID requestId, UUID donorId);

    /**
     * Check if a donor has an ACTIVE acceptance for a request.
     */
    boolean existsByRequestIdAndDonorIdAndStatus(UUID requestId, UUID donorId, AcceptanceStatus status);

    /**
     * Count ACTIVE acceptances for a request (donors committed to donate).
     */
    long countByRequestIdAndStatus(UUID requestId, AcceptanceStatus status);

    long countByDonorIdAndStatus(UUID donorId, AcceptanceStatus status);

    /**
     * Get all acceptances for a request.
     */
    List<DonorAcceptance> findByRequestIdOrderByAcceptedAtAsc(UUID requestId);

    /**
     * Get active acceptances for a request.
     */
    @Query("""
           SELECT da FROM DonorAcceptance da
           JOIN FETCH da.donor
           WHERE da.request.id = :requestId
             AND da.status = :status
           ORDER BY da.acceptedAt ASC
           """)
    List<DonorAcceptance> findByRequestIdAndStatusWithDonor(
            @Param("requestId") UUID requestId,
            @Param("status") AcceptanceStatus status);

    /**
     * Get all acceptances for a donor across all requests.
     */
    List<DonorAcceptance> findByDonorIdOrderByAcceptedAtDesc(UUID donorId);

    /**
     * Get active acceptances for a donor.
     */
    List<DonorAcceptance> findByDonorIdAndStatusOrderByAcceptedAtDesc(UUID donorId, AcceptanceStatus status);

    /** A closed request leaves its acceptances ACTIVE, so its status counts as well. */
    @Query("""
           SELECT da.donor.id FROM DonorAcceptance da
           WHERE da.status = com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus.ACTIVE
             AND da.request.status NOT IN :closed
           """)
    Set<UUID> findCommittedDonorIds(@Param("closed") Collection<RequestStatus> closed);

    @Query("""
           SELECT COUNT(da) > 0 FROM DonorAcceptance da
           WHERE da.donor.id = :donorId
             AND da.status = com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus.ACTIVE
             AND da.request.status NOT IN :closed
           """)
    boolean isCommitted(@Param("donorId") UUID donorId, @Param("closed") Collection<RequestStatus> closed);
}
