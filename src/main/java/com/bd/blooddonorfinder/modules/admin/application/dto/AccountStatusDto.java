package com.bd.blooddonorfinder.modules.admin.application.dto;

import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;
import com.bd.blooddonorfinder.modules.user.domain.model.User;

import java.util.List;
import java.util.UUID;

/** Whether an account is suspended, and every suspension so far, newest first. */
public record AccountStatusDto(UUID userId, String name, boolean suspended, List<Suspension> history) {

    public record Suspension(UUID id, String reason, String suspendedBy, long suspendedAtEpochMs,
                             String liftReason, String liftedBy, Long liftedAtEpochMs) {

        private static Suspension of(AccountSuspension suspension) {
            boolean lifted = suspension.getLiftedAt() != null;
            return new Suspension(suspension.getId(), suspension.getReason(),
                    suspension.getSuspendedBy().fullName(), suspension.getSuspendedAt().toEpochMilli(),
                    suspension.getLiftReason(), lifted ? suspension.getLiftedBy().fullName() : null,
                    lifted ? suspension.getLiftedAt().toEpochMilli() : null);
        }
    }

    public static AccountStatusDto of(User user, List<AccountSuspension> suspensions) {
        return new AccountStatusDto(user.getId(), user.fullName(), user.isSuspended(),
                suspensions.stream().map(Suspension::of).toList());
    }
}
