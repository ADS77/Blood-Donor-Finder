package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

public class AccountLockedException extends AuthException{
    public AccountLockedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
