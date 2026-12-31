package com.propertymanagement.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SSN at-rest encryption settings (prefix "app.ssn") for the applications
 * filing form (see SsnConverter).
 *
 * The secret comes from the SSN_SECRET environment variable and must never
 * be committed. SsnEncryptionConfig derives an AES-256 key from it at
 * startup. The "release" profile has NO fallback (same policy as
 * JWT_SECRET): a deployed server refuses to start without a real secret.
 */
@ConfigurationProperties(prefix = "app.ssn")
public record SsnProperties(String secret) {
}