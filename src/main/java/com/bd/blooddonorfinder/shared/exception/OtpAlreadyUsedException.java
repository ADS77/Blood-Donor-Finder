package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

public class OtpAlreadyUsedException extends AuthException{
    public OtpAlreadyUsedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
