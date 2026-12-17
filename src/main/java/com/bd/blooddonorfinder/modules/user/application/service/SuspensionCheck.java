package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.AccountSuspensionRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Keeps suspended people from signing in and tells them why. */
@Component
@RequiredArgsConstructor
public class SuspensionCheck {

    private final AccountSuspensionRepository suspensionRepository;

    /** Only call this for someone who has proven who they are: the message contains the reason. */
    public void requireNotSuspended(User user) {
        if (!user.isSuspended()) {
            return;
        }
        String reason = suspensionRepository.findByUserIdAndLiftedAtIsNull(user.getId())
                .map(AccountSuspension::getReason)
                .map(text -> " Reason: " + text)
                .orElse("");
        throw new AuthException(ErrorCode.ACCOUNT_SUSPENDED, "Your account is suspended." + reason);
    }
}
