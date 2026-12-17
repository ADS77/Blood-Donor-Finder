package com.bd.blooddonorfinder.modules.notification.domain.repository;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import java.util.Optional;
import com.bd.blooddonorfinder.modules.notification.domain.model.notification.Notification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    // Chat messages are shown and counted in the chat list only. Their rows stay,
    // for the push message and the digest email.

    /** Notification feed, newest first (keyset: everything older than the cursor). */
    // Two variants instead of a nullable cursor parameter; see
    // DocumentRepository.findActiveFeed for the reason.
    @Query("""
           SELECT n FROM Notification n
           WHERE n.recipient.id = :userId
             AND n.type <> "CHAT_MESSAGE"
           ORDER BY n.createdAt DESC
           """)
    List<Notification> findFeed(@Param("userId") UUID userId,
                                Pageable pageable);

    @Query("""
           SELECT n FROM Notification n
           WHERE n.recipient.id = :userId
             AND n.createdAt < :before
             AND n.type <> "CHAT_MESSAGE"
           ORDER BY n.createdAt DESC
           """)
    List<Notification> findFeedBefore(@Param("userId") UUID userId,
                                      @Param("before") LocalDateTime before,
                                      Pageable pageable);

    /** When this person was first told about something. */
    @Query("""
           SELECT MIN(n.createdAt) FROM Notification n
           WHERE n.recipient.id = :userId AND n.referenceId = :referenceId AND n.type = :type
           """)
    Optional<LocalDateTime> findFirstSentAt(@Param("userId") UUID userId, @Param("referenceId") UUID referenceId,
                                            @Param("type") NotificationType type);

    @Query("""
           SELECT COUNT(n) FROM Notification n
           WHERE n.recipient.id = :userId AND n.readAt IS NULL
             AND n.type <> "CHAT_MESSAGE"
           """)
    long countUnread(@Param("userId") UUID userId);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
           UPDATE Notification n SET n.readAt = :readAt
           WHERE n.recipient.id = :userId AND n.readAt IS NULL
             AND n.type <> "CHAT_MESSAGE"
           """)
    int markAllRead(@Param("userId") UUID userId, @Param("readAt") LocalDateTime readAt);

    /**
     * Marks the CHAT_MESSAGE notifications for one chat as read. Reading the
     * chat in the client keeps its messages out of the digest email; lifecycle
     * notifications (request accepted, donation completed, ...) still require
     * the explicit notification read endpoints.
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
           UPDATE Notification n SET n.readAt = :readAt
           WHERE n.recipient.id = :userId
             AND n.referenceId = :chatId
             AND n.type = "CHAT_MESSAGE"
             AND n.readAt IS NULL
           """)
    int markChatMessagesRead(@Param("userId") UUID userId,
                             @Param("chatId") UUID chatId,
                             @Param("readAt") LocalDateTime readAt);

    // ── digest worker ───────────────────────────────────────────────────

    /**
     * Users with unread notifications that have never been digested.
     *
     * <p>Keyset-paginated by recipient id (stable, no duplicates) and excludes
     * users still inside the digest cooldown. Without the cursor and cooldown
     * filter a batch of skipped users would be fetched forever.</p>
     */
    @Query(value = """
           SELECT DISTINCT n.recipient_id FROM notification n
           WHERE n.read_at IS NULL AND n.email_digest_at IS NULL AND n.created_at < :cutoff
             AND NOT EXISTS (
                 SELECT 1 FROM notification d
                 WHERE d.recipient_id = n.recipient_id AND d.email_digest_at > :cooldownCutoff
             )
             AND (CAST(:afterId AS uuid) IS NULL OR n.recipient_id > CAST(:afterId AS uuid))
           ORDER BY n.recipient_id
           LIMIT :limit
           """, nativeQuery = true)
    List<UUID> findDigestCandidateUserIds(@Param("cutoff") LocalDateTime cutoff,
                                          @Param("cooldownCutoff") LocalDateTime cooldownCutoff,
                                          @Param("afterId") UUID afterId,
                                          @Param("limit") int limit);

    /** The user's oldest undigested unread notifications (top of the digest email). */
    @Query("""
           SELECT n FROM Notification n
           WHERE n.recipient.id = :userId
             AND n.readAt IS NULL AND n.emailDigestAt IS NULL
           ORDER BY n.createdAt ASC
           """)
    List<Notification> findUndigestedUnread(@Param("userId") UUID userId, Pageable pageable);

    @Transactional
    @Modifying
    @Query("""
           UPDATE Notification n SET n.emailDigestAt = :digestedAt
           WHERE n.id IN :ids
           """)
    int markDigested(@Param("ids") List<UUID> ids, @Param("digestedAt") LocalDateTime digestedAt);
}
