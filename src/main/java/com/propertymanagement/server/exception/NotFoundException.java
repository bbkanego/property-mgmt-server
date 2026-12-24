package com.propertymanagement.server.exception;

/**
 * Thrown when a resource id does not exist (e.g. GET /api/owners/99 for an
 * unregistered owner). Mapped to HTTP 404 "not_found" with the exception
 * message as the detail.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
