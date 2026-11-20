package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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
           SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.ACCEPTED,
               b.acceptedDonor = :donor,
               b.acceptedAt = :acceptedAt
           WHERE b.id = :requestId AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING
           """)
    int acceptAtomically(@Param("requestId") UUID requestId,
                         @Param("donor") com.bd.blooddonorfinder.modules.user.domain.model.User donor,
                         @Param("acceptedAt") Instant acceptedAt);

    /** Loads the requester and the accepted donor for identity checks. */
    @EntityGraph(attributePaths = {"requester", "acceptedDonor"})
    Optional<BloodRequest> findWithParticipantsById(UUID id);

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
             AND (:acceptedDonorId IS NULL OR b.acceptedDonor.id = :acceptedDonorId)
           """)
    Page<BloodRequest> search(@Param("statuses") Collection<RequestStatus> statuses,
                              @Param("bloodGroup") BloodGroup bloodGroup,
                              @Param("urgency") RequestUrgency urgency,
                              @Param("requesterId") UUID requesterId,
                              @Param("acceptedDonorId") UUID acceptedDonorId,
                              Pageable pageable);

    /** In-flight requests (PENDING/ACCEPTED/PENDING_APPROVAL/DISPUTED) for one requester. */
    long countByRequester_IdAndStatusIn(UUID requesterId, Collection<RequestStatus> statuses);

    /**
     * Donor marks the donation complete: ACCEPTED → PENDING_APPROVAL, only when
     * this donor is the accepted one. Returns 1 on success, 0 otherwise.
     */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
           SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING_APPROVAL,
               b.donatedAt = :donatedAt,
               b.completionNotes = :notes,
               b.completionRequestedAt = :now
           WHERE b.id = :requestId
             AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.ACCEPTED
             AND b.acceptedDonor.id = :donorId
           """)
    int markCompleteAtomically(@Param("requestId") UUID requestId,
                               @Param("donorId") UUID donorId,
                               @Param("donatedAt") Instant donatedAt,
                               @Param("notes") String notes,
                               @Param("now") Instant now);

    /**
     * Requester approves: PENDING_APPROVAL → FULFILLED. The conditional update
     * is the race guard — only one approval can ever transition the state, so
     * donation_record (unique per request) can never be double-written.
     */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
           SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.FULFILLED,
               b.completedAt = :now
           WHERE b.id = :requestId
             AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING_APPROVAL
           """)
    int transitionToFulfilled(@Param("requestId") UUID requestId, @Param("now") Instant now);

    /**
     * Requester cancels their own request: PENDING → CANCELLED. Cancel is only
     * legal before a donor accepts; afterwards the flow belongs to the
     * donation lifecycle. Returns 1 on success, 0 when raced or wrong-state.
     */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
           SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.CANCELLED
           WHERE b.id = :requestId
             AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING
             AND b.requester.id = :requesterId
           """)
    int cancelAtomically(@Param("requestId") UUID requestId, @Param("requesterId") UUID requesterId);

    /** Requester disputes: PENDING_APPROVAL → DISPUTED. Returns 0 when raced. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
           SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.DISPUTED,
               b.disputedAt = :now,
               b.disputeReason = :reason
           WHERE b.id = :requestId
             AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING_APPROVAL
           """)
    int transitionToDisputed(@Param("requestId") UUID requestId,
                             @Param("reason") String reason,
                             @Param("now") Instant now);

    /** Auto-approval sweep: PENDING_APPROVAL requests whose completion claim is stale. */
    @Query("""
           SELECT b.id FROM BloodRequest b
           WHERE b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING_APPROVAL
             AND b.completionRequestedAt < :cutoff
           """)
    List<UUID> findStaleCompletionIds(@Param("cutoff") Instant cutoff, Pageable pageable);

    /**
     * Bulk-expiry: every PENDING request past its TTL becomes EXPIRED in one
     * statement (cannot touch accepted/completed requests).
     */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
              SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.EXPIRED
            WHERE b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING
              AND b.expiresAt < :now
           """)
    int expireStaleRequests(@Param("now") LocalDateTime now);

    /** Unanswered URGENT/CRITICAL requests whose next escalation window has arrived. */
    @Query("""
           SELECT b FROM BloodRequest b
           WHERE b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING
             AND b.urgency IN (com.bd.blooddonorfinder.modules.notification.domain.model.RequestUrgency.URGENT,
                               com.bd.blooddonorfinder.modules.notification.domain.model.RequestUrgency.CRITICAL)
             AND b.escalationLevel < :maxLevel
             AND COALESCE(b.lastEscalatedAt, b.requestTime) < :cutoff
           """)
    List<BloodRequest> findEscalationCandidates(@Param("cutoff") LocalDateTime cutoff,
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

    /** Admin adjudicates a dispute in the donor's favour: DISPUTED → FULFILLED. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
              SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.FULFILLED,
                  b.completedAt = :now,
                  b.adminNote = :note
            WHERE b.id = :requestId
              AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.DISPUTED
           """)
    int adminResolveDisputedToApproved(@Param("requestId") UUID requestId,
                                       @Param("note") String note,
                                       @Param("now") Instant now);

    /** Admin adjudicates a dispute against the claim: DISPUTED → CANCELLED. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE BloodRequest b
              SET b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.CANCELLED,
                  b.adminNote = :note
            WHERE b.id = :requestId
              AND b.status = com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.DISPUTED
           """)
    int adminResolveDisputedToCancelled(@Param("requestId") UUID requestId,
                                        @Param("note") String note,
                                        @Param("now") Instant now);
}
