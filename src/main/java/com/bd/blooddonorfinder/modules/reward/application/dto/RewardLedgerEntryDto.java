package com.bd.blooddonorfinder.modules.reward.application.dto;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEntry;

import java.util.Set;
import java.util.UUID;

/**
 * One entry as an admin sees it.
 *
 * @param reversible false when it was reversed already, or is a reversal itself
 */
public record RewardLedgerEntryDto(UUID id, String code, int points, long createdAtEpochMs, String note,
                                   boolean reversed, boolean reversible) {

    public static RewardLedgerEntryDto of(RewardEntry entry, Set<UUID> reversedIds) {
        boolean reversed = reversedIds.contains(entry.getId());
        return new RewardLedgerEntryDto(entry.getId(), entry.getCode().name(), entry.getPoints(),
                entry.getCreatedAt().toEpochMilli(), entry.getNote(), reversed,
                !reversed && entry.getCode() != RewardCode.REVERSED);
    }
}
