package com.bd.blooddonorfinder.modules.chat.application.dto;

import java.util.UUID;

/** Chat inbox entry for one side of a request conversation. */
public record ChatSummaryDto(
        UUID chatId,
        UUID requestId,
        UUID counterpartId,
        String counterpartName,
        String lastMessagePreview,
        Long lastMessageAtEpochMs,
        long unreadCount,
        String status) {
}
