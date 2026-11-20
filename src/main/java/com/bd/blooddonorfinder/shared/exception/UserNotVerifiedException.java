package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

public class UserNotVerifiedException extends AuthException{
    public UserNotVerifiedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
