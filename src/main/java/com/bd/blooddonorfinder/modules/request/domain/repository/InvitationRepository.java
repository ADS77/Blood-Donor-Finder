package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.model.InvitationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    @Query(value = "SELECT * FROM invitation i WHERE i.request_id = :requestId AND i.status = CAST(:status AS invitation_status)", nativeQuery = true)
    List<Invitation> findByRequestIdAndStatus(@Param("requestId") UUID requestId, @Param("status") String status);

    @Query(value = "SELECT * FROM invitation i WHERE i.donor_id = :donorId AND i.status = CAST(:status AS invitation_status) ORDER BY i.invited_at DESC", nativeQuery = true)
    List<Invitation> findByDonorIdAndStatusOrderByInvitedAtDesc(@Param("donorId") UUID donorId, @Param("status") String status);

    Optional<Invitation> findByRequestIdAndDonorId(UUID requestId, UUID donorId);

    @Query(value = "SELECT * FROM invitation i WHERE i.request_id = :requestId AND i.donor_id = :donorId AND i.status = CAST(:status AS invitation_status)", nativeQuery = true)
    Optional<Invitation> findByRequestIdAndDonorIdAndStatus(@Param("requestId") UUID requestId, @Param("donorId") UUID donorId, @Param("status") String status);

    boolean existsByRequestIdAndDonorId(UUID requestId, UUID donorId);

    List<Invitation> findByRequestIdOrderByInvitedAtDesc(UUID requestId);

    @Query(value = "SELECT * FROM invitation i WHERE i.donor_id = :donorId AND i.status::text IN (:statuses) ORDER BY i.invited_at DESC", nativeQuery = true)
    List<Invitation> findByDonorIdAndStatusIn(@Param("donorId") UUID donorId, @Param("statuses") List<String> statuses);

    @Query("SELECT i FROM Invitation i WHERE i.status = 'PENDING' AND i.expiresAt < :now")
    List<Invitation> findExpiredInvitations(@Param("now") Instant now, Pageable pageable);

    @Query("SELECT COUNT(i) FROM Invitation i WHERE i.request.id = :requestId AND i.status = 'ACCEPTED'")
    long countAcceptedByRequest(UUID requestId);

    /** Count all invitations for a request (total sent). */
    @Query("SELECT COUNT(i) FROM Invitation i WHERE i.request.id = :requestId")
    long countByRequestId(@Param("requestId") UUID requestId);

    /** Count invitations by request and status. */
    @Query(value = "SELECT COUNT(*) FROM invitation i WHERE i.request_id = :requestId AND i.status = CAST(:status AS invitation_status)", nativeQuery = true)
    long countByRequestIdAndStatus(@Param("requestId") UUID requestId, @Param("status") String status);

    /** Withdraw all pending invitations for a user (account deletion). */
    @Modifying
    @Query("""
           UPDATE Invitation i SET i.status = 'WITHDRAWN', i.updatedAt = CURRENT_TIMESTAMP
           WHERE (i.donor.id = :userId OR i.requester.id = :userId)
             AND i.status = 'PENDING'
           """)
    int cancelAllPendingForUser(@Param("userId") UUID userId);

    /** A donor who accepts the request itself has answered their invitation too. */
    @Modifying
    @Query("""
           UPDATE Invitation i SET i.status = 'ACCEPTED', i.respondedAt = :now, i.updatedAt = :now
           WHERE i.request.id = :requestId
             AND i.donor.id = :donorId
             AND i.status = 'PENDING'
           """)
    int acceptPendingForDonor(@Param("requestId") UUID requestId, @Param("donorId") UUID donorId,
                              @Param("now") Instant now);

    /** Withdraw all pending invitations for a request (request cancellation cascade). */
    @Modifying
    @Query("""
           UPDATE Invitation i SET i.status = 'WITHDRAWN', i.updatedAt = CURRENT_TIMESTAMP
           WHERE i.request.id = :requestId
             AND i.status = 'PENDING'
           """)
    int withdrawAllPendingForRequest(@Param("requestId") UUID requestId);

    /** Expire all pending invitations for a request (request expiry cascade). */
    @Modifying
    @Query("""
           UPDATE Invitation i SET i.status = 'EXPIRED', i.updatedAt = CURRENT_TIMESTAMP
           WHERE i.request.id = :requestId
             AND i.status = 'PENDING'
           """)
    int expireAllPendingForRequest(@Param("requestId") UUID requestId);
}
