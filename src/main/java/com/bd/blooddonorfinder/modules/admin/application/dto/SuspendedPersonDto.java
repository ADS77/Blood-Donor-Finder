package com.bd.blooddonorfinder.modules.admin.application.dto;

import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;

import java.util.UUID;

/** Someone who can't sign in at the moment. */
public record SuspendedPersonDto(UUID userId, String name, String reason, long suspendedAtEpochMs) {

    public static SuspendedPersonDto of(AccountSuspension suspension) {
        return new SuspendedPersonDto(suspension.getUser().getId(), suspension.getUser().fullName(),
                suspension.getReason(), suspension.getSuspendedAt().toEpochMilli());
    }
}
