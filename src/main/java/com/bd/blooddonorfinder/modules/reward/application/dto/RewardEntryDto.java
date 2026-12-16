package com.bd.blooddonorfinder.modules.reward.application.dto;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEntry;

import java.util.UUID;

/** @param code a {@code RewardCode}; the app has the text for it */
public record RewardEntryDto(UUID id, String code, int points, UUID sourceId, long createdAtEpochMs) {

    public static RewardEntryDto of(RewardEntry entry) {
        return new RewardEntryDto(entry.getId(), entry.getCode().name(), entry.getPoints(), entry.getSourceId(),
                entry.getCreatedAt().toEpochMilli());
    }
}
