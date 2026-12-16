package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

import java.util.UUID;

/**
 * Raised at login, after the password was checked. It carries the user id so
 * the client can go on to the code that finishes the registration.
 */
public class UserNotVerifiedException extends AuthException{
    private final UUID userId;

    public UserNotVerifiedException(UUID userId, String message) {
        super(ErrorCode.USER_NOT_VERIFIED, message);
        this.userId = userId;
    }

    public UUID getUserId() {
        return userId;
    }
}
