package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.model.InvitationStatus;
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

    List<Invitation> findByRequestIdAndStatus(UUID requestId, InvitationStatus status);

    List<Invitation> findByDonorIdAndStatusOrderByInvitedAtDesc(UUID donorId, InvitationStatus status);

    Optional<Invitation> findByRequestIdAndDonorId(UUID requestId, UUID donorId);

    Optional<Invitation> findByRequestIdAndDonorIdAndStatus(UUID requestId, UUID donorId, InvitationStatus status);

    boolean existsByRequestIdAndDonorId(UUID requestId, UUID donorId);

    @Query("SELECT i FROM Invitation i WHERE i.donor.id = :donorId AND i.status IN :statuses ORDER BY i.invitedAt DESC")
    List<Invitation> findByDonorIdAndStatusIn(UUID donorId, List<InvitationStatus> statuses);

    @Query("SELECT i FROM Invitation i WHERE i.status = 'PENDING' AND i.expiresAt < :now")
    List<Invitation> findExpiredInvitations(Instant now);

    @Query("SELECT COUNT(i) FROM Invitation i WHERE i.request.id = :requestId AND i.status = 'ACCEPTED'")
    long countAcceptedByRequest(UUID requestId);

    /** Cancel all pending invitations for a user (account deletion). */
    @Modifying
    @Query("""
           UPDATE Invitation i SET i.status = 'CANCELLED'
           WHERE (i.donor.id = :userId OR i.request.requester.id = :userId)
             AND i.status = 'PENDING'
           """)
    int cancelAllPendingForUser(@Param("userId") UUID userId);
}
