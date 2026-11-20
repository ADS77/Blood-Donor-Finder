package com.bd.blooddonorfinder.shared.exception;

import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;

public class InvalidOtpPurposeException extends AuthException{
    public InvalidOtpPurposeException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
