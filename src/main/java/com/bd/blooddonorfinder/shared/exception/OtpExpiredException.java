package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

public class OtpExpiredException extends AuthException{
    public OtpExpiredException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
