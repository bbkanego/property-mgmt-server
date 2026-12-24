package com.propertymanagement.server.web;

import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidCredentialsException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.security.JwtValidationException;
import java.util.stream.Collectors;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Central error handling.
 *
 * All errors are reported as { "error": <code>, "message": <text> } so the
 * UI (and the BFF's clients) get one consistent contract:
 *
 *   400 invalid_request      — malformed body / missing or invalid fields
 *   401 invalid_credentials  — login did not match a user
 *   401 invalid_token        — bearer token invalid or expired
 *   403 forbidden            — authenticated, but the role may not do this
 *   404 not_found            — unknown resource
 *   405 method_not_allowed   — HTTP method not supported for this resource
 *   409 conflict             — write violates a uniqueness/business rule
 *   500 internal_error       — anything unexpected
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Map<String, String> invalidCredentials() {
        return Map.of(
                "error", "invalid_credentials",
                "message", "Invalid username or password.");
    }

    @ExceptionHandler(JwtValidationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Map<String, String> invalidToken(JwtValidationException e) {
        return Map.of("error", "invalid_token", "message", e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> validationFailed(MethodArgumentNotValidException e) {
        String details = e.getBindingResult().getFieldErrors().stream()
                .map(error -> "'" + error.getField() + "' " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return Map.of(
                "error", "invalid_request",
                "message", details.isEmpty() ? "Invalid request." : "Invalid request: " + details + ".");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> typeMismatch(MethodArgumentTypeMismatchException e) {
        return Map.of(
                "error", "invalid_request",
                "message", "Invalid value '" + e.getValue() + "' for parameter '" + e.getName() + "'.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> unreadableBody() {
        return Map.of(
                "error", "invalid_request",
                "message", "Malformed request body.");
    }

    @ExceptionHandler(InvalidRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> invalidRequest(InvalidRequestException e) {
        return Map.of("error", "invalid_request", "message", e.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> notFound(NotFoundException e) {
        return Map.of("error", "not_found", "message", e.getMessage());
    }

    @ExceptionHandler({ NoHandlerFoundException.class, NoResourceFoundException.class })
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> noHandler() {
        return Map.of(
                "error", "not_found",
                "message", "Resource not found.");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public Map<String, String> methodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return Map.of(
                "error", "method_not_allowed",
                "message", e.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> conflict(ConflictException e) {
        return Map.of("error", "conflict", "message", e.getMessage());
    }

    // Covers AccessDeniedException and the AuthorizationDeniedException that
    // Spring Security 6.3+ throws from @PreAuthorize checks. Without this
    // handler the 500 catch-all below would report role denials as bugs.
    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Map<String, String> forbidden() {
        return Map.of(
                "error", "forbidden",
                "message", "You do not have permission to perform this action.");
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String, String> internalError(Exception e) {
        // Log the detail server-side; keep the client response generic.
        // (A logger would be added here once logging conventions are set.)
        return Map.of(
                "error", "internal_error",
                "message", "Unexpected error. Please try again.");
    }
}
