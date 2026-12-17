package com.bd.blooddonorfinder.modules.notification.application.service;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.application.dto.NotificationDto;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Facebook-style notification center: every product event becomes exactly one
 * persisted notification + realtime WS push. This service is the ONLY write
 * path — no component emails users for product events; the daily digest
 * worker is the sole email producer.
 */
public interface NotificationService {

    /**
     * Creates a notification and pushes it to the recipient's
     * {@code /user/queue/notifications} after the current transaction commits.
     *
     * @param referenceId entity to deep-link to (chat id, request id, ...)
     * @param payload     per-type content, e.g. {senderName, preview, action}
     */
    NotificationDto notify(UUID recipientId, NotificationType type, UUID referenceId, Map<String, Object> payload);

    /** Feed, newest first; pass {@code beforeEpochMs} for keyset pagination (load-more). */
    List<NotificationDto> getNotifications(UUID userId, Long beforeEpochMs, Integer size);

    long getUnreadCount(UUID userId);

    void markRead(UUID userId, UUID notificationId);

    /** Marks everything read; returns the number of updated rows. */
    int markAllRead(UUID userId);

    /**
     * Marks the CHAT_MESSAGE notifications for one chat read, so that the
     * digest email leaves them out. The feed never contains them.
     */
    int markChatMessagesRead(UUID userId, UUID chatId);
}
