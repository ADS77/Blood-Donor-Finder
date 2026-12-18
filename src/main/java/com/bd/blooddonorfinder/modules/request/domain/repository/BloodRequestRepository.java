package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BloodRequestRepository extends JpaRepository<BloodRequest, UUID> {

    /**
     * Atomic accept: only the FIRST donor to accept a PENDING request wins.
     * Returns 1 when this caller is the winner, 0 when another donor was faster
     * or the request is no longer open.
     */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
           SET b.status = "ACCEPTED",
               b.acceptedDonor = :donor,
               b.acceptedAt = :acceptedAt
           WHERE b.id = :requestId AND b.status = "PENDING"
           """)
    int acceptAtomically(@Param("requestId") UUID requestId,
                         @Param("donor") com.bd.blooddonorfinder.modules.user.domain.model.User donor,
                         @Param("acceptedAt") Instant acceptedAt);

    /** Loads the requester and the accepted donor for identity checks. */
    @EntityGraph(attributePaths = {"requester", "acceptedDonor"})
    Optional<BloodRequest> findWithParticipantsById(UUID id);

    /**
     * Loads the request and locks its row until the transaction ends. For
     * transitions that also change acceptances, where one conditional UPDATE
     * cannot guard the whole step. No entity graph: Postgres cannot lock the
     * nullable side of an outer join.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BloodRequest b WHERE b.id = :requestId")
    Optional<BloodRequest> findForUpdateById(@Param("requestId") UUID requestId);

    /**
     * Holds the request's state until the transaction ends without loading it:
     * waits for a running transition and blocks the next one.
     */
    @Query(value = "SELECT r.id FROM blood_request r WHERE r.id = :requestId FOR SHARE", nativeQuery = true)
    Optional<UUID> lockForShare(@Param("requestId") UUID requestId);

    /**
     * Read model for the request list. Every filter is optional; the service
     * decides which statuses a caller may see and passes a non-empty set.
     * Participants are fetched eagerly because the response maps both of them.
     */
    @EntityGraph(attributePaths = {"requester", "acceptedDonor"})
    @Query("""
           SELECT b FROM BloodRequest b
           WHERE b.status IN :statuses
             AND (:bloodGroup IS NULL OR b.bloodGroup = :bloodGroup)
             AND (:urgency IS NULL OR b.urgency = :urgency)
             AND (:requesterId IS NULL OR b.requester.id = :requesterId)
             AND (:acceptedDonorId IS NULL
                  OR b.acceptedDonor.id = :acceptedDonorId
                  OR EXISTS (SELECT 1 FROM DonorAcceptance da
                             WHERE da.request = b
                               AND da.donor.id = :acceptedDonorId
                               AND da.status <> com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus.WITHDRAWN))
           """)
    Page<BloodRequest> search(@Param("statuses") Collection<RequestStatus> statuses,
                              @Param("bloodGroup") BloodGroup bloodGroup,
                              @Param("urgency") RequestUrgency urgency,
                              @Param("requesterId") UUID requesterId,
                              @Param("acceptedDonorId") UUID acceptedDonorId,
                              Pageable pageable);

    /** Donor feed: requests of a group the caller can give to, with a unit that has no donor, see {@link BloodRequest#isAcceptingDonors()}, and no block between the two people. */
    @EntityGraph(attributePaths = {"requester", "acceptedDonor"})
    @Query("""
           SELECT b FROM BloodRequest b
           WHERE (b.status = "PENDING"
                  OR (b.status IN ("PENDING_APPROVAL", "DISPUTED")
                      AND b.activeAcceptedCount < COALESCE(b.requiredQuantity, 1)))
             AND (:bloodGroup IS NULL OR b.bloodGroup = :bloodGroup)
             AND b.bloodGroup IN :donatableGroups
             AND (:urgency IS NULL OR b.urgency = :urgency)
             AND NOT EXISTS (
                 SELECT 1 FROM UserBlock ub
                 WHERE (ub.blockerUser.id = :callerId AND ub.blockedUser = b.requester)
                    OR (ub.blockedUser.id = :callerId AND ub.blockerUser = b.requester))
           """)
    Page<BloodRequest> searchAcceptingDonors(@Param("callerId") UUID callerId,
                                             @Param("donatableGroups") Collection<BloodGroup> donatableGroups,
                                             @Param("bloodGroup") BloodGroup bloodGroup,
                                             @Param("urgency") RequestUrgency urgency,
                                             Pageable pageable);

    /** Donations the requester disputes, longest waiting first. */
    @Query("""
           SELECT b FROM BloodRequest b JOIN FETCH b.requester JOIN FETCH b.acceptedDonor
           WHERE b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.DISPUTED
           ORDER BY b.disputedAt
           """)
    List<BloodRequest> findDisputed(Pageable pageable);

    /** In-flight requests (PENDING/ACCEPTED/PENDING_APPROVAL/DISPUTED) for one requester. */
    long countByRequester_IdAndStatusIn(UUID requesterId, Collection<RequestStatus> statuses);

    /** Auto-approval sweep: PENDING_APPROVAL requests whose completion claim is stale. */
    @Query("""
           SELECT b.id FROM BloodRequest b
           WHERE b.status = "PENDING_APPROVAL"
             AND b.completionRequestedAt < :cutoff
           """)
    List<UUID> findStaleCompletionIds(@Param("cutoff") Instant cutoff, Pageable pageable);

    /** Expiry sweep: PENDING requests past their TTL, oldest first. */
    @Query("""
           SELECT b.id FROM BloodRequest b
           WHERE b.status = "PENDING"
             AND b.expiresAt < :now
           ORDER BY b.expiresAt
           """)
    List<UUID> findExpiredRequestIds(@Param("now") LocalDateTime now, Pageable pageable);

    /**
     * Requests of one urgency that still need donors and are due for an alert:
     * new ones at once, the others after their interval. Requests without
     * coordinates are left out, they would fill the batch on every sweep.
     */
    @Query("""
           SELECT b FROM BloodRequest b
           WHERE (b.status = "PENDING"
                  OR (b.status IN ("PENDING_APPROVAL", "DISPUTED")
                      AND b.activeAcceptedCount < COALESCE(b.requiredQuantity, 1)))
             AND b.urgency = :urgency
             AND b.escalationLevel < :maxLevel
             AND (b.lastEscalatedAt IS NULL OR b.lastEscalatedAt < :cutoff)
             AND b.geoLocation.latitude IS NOT NULL
             AND b.geoLocation.longitude IS NOT NULL
           ORDER BY COALESCE(b.lastEscalatedAt, b.requestTime)
           """)
    List<BloodRequest> findEscalationCandidates(@Param("urgency") RequestUrgency urgency,
                                                @Param("cutoff") LocalDateTime cutoff,
                                                @Param("maxLevel") int maxLevel, Pageable pageable);

    /** Advances the escalation marker (idempotent per sweep via ShedLock). */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
              SET b.escalationLevel = b.escalationLevel + 1,
                  b.lastEscalatedAt = :now,
                  b.alertedUserIds = :alertedIds
            WHERE b.id = :requestId
           """)
    int applyEscalation(@Param("requestId") UUID requestId,
                        @Param("alertedIds") List<String> alertedIds,
                        @Param("now") LocalDateTime now);

    /** One person's own requests in the given states (account deletion). */
    @Query("SELECT b.id FROM BloodRequest b WHERE b.requester.id = :userId AND b.status IN :statuses")
    List<UUID> findIdsByRequesterAndStatusIn(@Param("userId") UUID userId,
                                             @Param("statuses") Collection<RequestStatus> statuses);
}
