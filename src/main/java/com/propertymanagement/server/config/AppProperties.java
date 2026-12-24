package com.propertymanagement.server.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed access to the application's own configuration (prefix "app").
 * See src/main/resources/application.yml for the defaults and the
 * environment variables that override them.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors) {

    /** Settings for the HS256 access tokens issued by the login endpoint. */
    public record Jwt(String secret, String issuer, String audience, long ttlSeconds) {
    }

    /** Origins permitted to call the server directly (CORS). */
    public record Cors(List<String> allowedOrigins) {
    }
}
