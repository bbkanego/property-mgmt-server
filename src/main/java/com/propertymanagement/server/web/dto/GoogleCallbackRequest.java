package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /api/auth/google/callback — the authorization code and the
 * state token Google bounced back with the redirect. Both are required;
 * the state must match one the server issued via
 * GET /api/auth/google/authorize and has not expired or been redeemed.
 */
public record GoogleCallbackRequest(
        @NotBlank String code,
        @NotBlank String state) {
}