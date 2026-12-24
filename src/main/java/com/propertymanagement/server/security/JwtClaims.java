package com.propertymanagement.server.security;

import java.time.Instant;

/**
 * The claims carried inside an access token, as decoded by JwtService.
 * Mirrors the shape the UI consumes via GET /api/me.
 *
 * role is null for tokens issued before the role claim existed; callers
 * treat that as VIEWER (the users table's default — the least-privileged
 * role), so pre-upgrade sessions degrade safely instead of being denied
 * outright or granted broad access.
 */
public record JwtClaims(
        String subject,
        String username,
        String email,
        String scope,
        String role,
        Instant issuedAt,
        Instant expiresAt) {
}
