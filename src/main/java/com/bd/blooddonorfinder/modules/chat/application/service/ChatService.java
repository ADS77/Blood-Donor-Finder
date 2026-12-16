package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.modules.chat.application.dto.ChatMessageDto;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatMessagesResponse;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatSummaryDto;

import java.util.List;
import java.util.UUID;

/**
 * Chat lifecycle and messaging. This is a state machine of its own: opening a
 * conversation is explicit and idempotent, and does not happen as a side
 * effect of a blood-request transition. Every operation re-verifies that the
 * caller is a participant.
 */
public interface ChatService {

    /**
     * Opens the private conversation between the requester and one donor,
     * returning the existing chat when there is one. A donor always gets their
     * own; the requester picks the donor with {@code donorId}, or gets the
     * request's current donor when it is null. Creating the chat notifies and
     * pushes to the other participant.
     */
    ChatSummaryDto openChat(UUID requestId, UUID callerId, UUID donorId);

    /**
     * Closes every active chat of a request. Called when the request is
     * fulfilled, cancelled or expired, so chat rows are never mutated outside
     * this service. Closed chats stay readable.
     */
    void closeChatsForRequest(UUID requestId);

    /** Closes one donor's chat, if there is one, because they left the request. */
    void closeChat(UUID requestId, UUID donorId);

    List<ChatSummaryDto> getMyChats(UUID userId);

    /**
     * Keyset-paginated history. {@code afterEpochMs == null} returns the latest
     * page; otherwise all messages created at/after the cursor (ascending).
     */
    ChatMessagesResponse getMessages(UUID chatId, UUID callerId, Long afterEpochMs, Integer size);

    ChatMessageDto sendMessage(UUID chatId, UUID senderId, String body);

    /** Marks every counterpart message in the chat as read and pushes a receipt. */
    void markRead(UUID chatId, UUID callerId);
}
