package com.propertymanagement.server.web.dto;

/**
 * Response of GET /api/auth/google/authorize.
 *
 * url is the Google authorization endpoint the browser must be redirected
 * to; state is the single-use CSRF token the client must send back
 * unchanged with the authorization code (see GoogleAuthService).
 */
public record GoogleAuthorizeResponse(String url, String state) {
}