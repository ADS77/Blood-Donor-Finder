package com.bd.blooddonorfinder.shared.exception;

/**
 * Thrown when a user attempts to access a resource they don't have permission for.
 * Maps to HTTP 403.
 */
public class AccessNotAllowedException extends RuntimeException {

    public AccessNotAllowedException(String message) {
        super(message);
    }

    public AccessNotAllowedException() {
        super("Access denied");
    }
}
