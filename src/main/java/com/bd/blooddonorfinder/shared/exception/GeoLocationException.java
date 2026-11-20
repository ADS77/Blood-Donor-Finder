package com.bd.blooddonorfinder.shared.exception;

public class GeoLocationException extends RuntimeException{
    public GeoLocationException(String message, Throwable...  cause){
        super(message, cause[0]);
    }
}
