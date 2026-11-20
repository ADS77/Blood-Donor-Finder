package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

public class InvalidOtpException extends AuthException{
    public InvalidOtpException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
