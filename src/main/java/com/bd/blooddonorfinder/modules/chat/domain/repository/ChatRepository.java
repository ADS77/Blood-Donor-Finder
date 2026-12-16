package com.bd.blooddonorfinder.modules.chat.domain.repository;

import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ChatRepository extends JpaRepository<Chat, UUID> {

    /**
     * Idempotent conversation creation. The unique constraint on (request,
     * donor) is the arbiter, so concurrent opens by the requester and donor converge on
     * a single row instead of racing a find-then-insert. The insert is also
     * conditional on the request still being open and on this donor not having
     * withdrawn, so a concurrent change cannot open a conversation.
     */
    @Transactional
    @Modifying
    @Query(value = """
           INSERT INTO chat (id, request_id, requester_id, donor_id, status, created_at)
           SELECT :id, :requestId, :requesterId, :donorId, 'ACTIVE', :createdAt
           WHERE EXISTS (
               SELECT 1 FROM blood_request r
               WHERE r.id = :requestId
                 AND r.status IN ('PENDING', 'ACCEPTED', 'PENDING_APPROVAL', 'DISPUTED')
                 AND (r.accepted_donor_id = :donorId
                      OR EXISTS (SELECT 1 FROM donor_acceptance da
                                 WHERE da.request_id = r.id
                                   AND da.donor_id = :donorId
                                   AND da.status <> 'WITHDRAWN'))
           )
           ON CONFLICT (request_id, donor_id) DO NOTHING
           """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
                       @Param("requestId") UUID requestId,
                       @Param("requesterId") UUID requesterId,
                       @Param("donorId") UUID donorId,
                       @Param("createdAt") LocalDateTime createdAt);

    @EntityGraph(attributePaths = {"request", "requester", "donor"})
    Optional<Chat> findByRequestIdAndDonorId(UUID requestId, UUID donorId);

    List<Chat> findAllByRequestIdAndStatus(UUID requestId, ChatStatus status);

    @EntityGraph(attributePaths = {"request", "requester", "donor"})
    Optional<Chat> findWithParticipantsById(UUID id);

    /** All chats where the user is either the requester or the accepted donor. */
    @Query("""
           SELECT c FROM Chat c
           WHERE c.requester.id = :userId OR c.donor.id = :userId
           ORDER BY c.createdAt DESC
           """)
    @EntityGraph(attributePaths = {"request", "requester", "donor"})
    List<Chat> findMyChats(@Param("userId") UUID userId, Pageable pageable);

    /** Close all active chats for a user (account deletion). */
    @Transactional
    @Modifying
    @Query("""
           UPDATE Chat c SET c.status = 'CLOSED'
           WHERE (c.requester.id = :userId OR c.donor.id = :userId)
             AND c.status = 'ACTIVE'
           """)
    int closeAllChatsForUser(@Param("userId") UUID userId);
}
