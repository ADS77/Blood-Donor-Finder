package com.bd.blooddonorfinder.shared.exception;

public class DocumentMissingException extends RuntimeException{
    public DocumentMissingException(String msg){
        super(msg);
    }
}
