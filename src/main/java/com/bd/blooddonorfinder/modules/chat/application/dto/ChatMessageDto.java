package com.bd.blooddonorfinder.modules.chat.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;
import java.util.UUID;

/**
 * A chat message as delivered over WebSocket and REST backfill.
 * Timestamps are epoch-millis so clients can keep a simple numeric cursor.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatMessageDto(
        UUID id,
        UUID chatId,
        UUID senderId,
        String body,
        long createdAtEpochMs,
        Long readAtEpochMs,
        String messageType,                // TEXT, LOCATION, HOSPITAL, CONTACT, etc.
        Map<String, Object> metadata       // Structured data for non-text messages
) {
    /**
     * Backward-compatible constructor for text messages.
     */
    public ChatMessageDto(UUID id, UUID chatId, UUID senderId, String body,
                          long createdAtEpochMs, Long readAtEpochMs) {
        this(id, chatId, senderId, body, createdAtEpochMs, readAtEpochMs, "TEXT", null);
    }
}
