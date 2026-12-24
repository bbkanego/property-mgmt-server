package com.propertymanagement.server.exception;

/**
 * Thrown when a request is well-formed but a business rule rejects its
 * value (e.g. a property status outside active/maintenance/inactive).
 * Mapped to HTTP 400 "invalid_request" with the exception message as the
 * detail.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
