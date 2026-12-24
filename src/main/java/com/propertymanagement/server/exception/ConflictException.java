package com.propertymanagement.server.exception;

/**
 * Thrown when a write violates a business invariant the database also
 * enforces (e.g. a unit number already taken in a property). Mapped to
 * HTTP 409 "conflict" with the exception message as the detail.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
