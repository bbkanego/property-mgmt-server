package com.propertymanagement.server.exception;

/**
 * Thrown when login credentials do not match a registered user. Deliberately
 * used for both "unknown user" and "wrong password" so the API cannot be
 * used to enumerate valid usernames. Mapped to HTTP 401 "invalid_credentials".
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid username or password.");
    }
}
