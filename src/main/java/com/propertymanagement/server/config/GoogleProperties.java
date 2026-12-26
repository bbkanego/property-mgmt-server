package com.propertymanagement.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Google OAuth settings (prefix "app.google") for the authorization-code
 * sign-in flow (see GoogleAuthService).
 *
 * clientId/clientSecret come from a Google Cloud Console OAuth client and
 * are supplied via environment variables — they must never be committed.
 * The endpoint URIs default to Google's production endpoints but are
 * overridable so integration tests can point them at a local mock.
 */
@ConfigurationProperties(prefix = "app.google")
public record GoogleProperties(
        String clientId,
        String clientSecret,
        String redirectUri,
        String authorizationUri,
        String tokenUri,
        String userInfoUri) {

    /** True when the credentials needed to run the flow are present. */
    public boolean isConfigured() {
        return isPresent(clientId) && isPresent(clientSecret) && isPresent(redirectUri);
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }
}
