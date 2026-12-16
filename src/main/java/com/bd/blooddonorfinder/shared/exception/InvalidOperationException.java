package com.bd.blooddonorfinder.shared.exception;

/**
 * Thrown when an operation cannot be performed due to business rule violations
 * (e.g., asking questions on non-pending invitations, scheduling without accepted donor).
 * Maps to HTTP 400.
 */
public class InvalidOperationException extends RuntimeException {

    public InvalidOperationException(String message) {
        super(message);
    }
}
