package com.propertymanagement.server.web.dto;

/**
 * Response of POST /api/auth/login — the same shape the Angular client's
 * AuthService.login() expects.
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
}
