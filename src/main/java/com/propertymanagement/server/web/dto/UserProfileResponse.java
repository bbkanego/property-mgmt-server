package com.propertymanagement.server.web.dto;

/**
 * Response of GET /api/me — the identity decoded from the bearer token,
 * matching the UserProfile interface in the Angular client.
 */
public record UserProfileResponse(
        String subject,
        String username,
        String email,
        String scope,
        String role,
        Long expiresAt) {
}
