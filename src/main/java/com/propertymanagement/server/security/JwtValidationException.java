package com.propertymanagement.server.security;

/**
 * Thrown when a bearer token fails validation (bad signature, wrong
 * issuer/audience, or expired). Mapped to HTTP 401 "invalid_token" by the
 * global exception handler / authentication filter.
 */
public class JwtValidationException extends RuntimeException {

    public JwtValidationException(String message) {
        super(message);
    }
}
