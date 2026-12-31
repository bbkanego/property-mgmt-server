package com.propertymanagement.server.security;

import com.propertymanagement.server.config.AppProperties;
import com.propertymanagement.server.domain.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/**
 * Issues and validates the HS256 access tokens used by the UI.
 *
 * The token contract mirrors the previous Node BFF:
 *   - sub                — stable user identifier (the users.id)
 *   - preferred_username — login name shown in the UI toolbar
 *   - email              — optional
 *   - scope              — "properties:read properties:write"
 *   - role               — account role (ADMIN/MANAGER/VIEWER/APPLICANT),
 *                         read by JwtAuthenticationFilter to populate the
 *                         Spring Security context
 *   - iat / exp          — issuance and expiry
 *
 * Provisioning note: when a real OAuth identity provider is connected, this
 * service is replaced by token exchange against the provider (JWKS-based
 * validation instead of a shared symmetric secret). The claims shape and the
 * /api/me response stay the same, so the UI does not change.
 */
@Service
public class JwtService {

    /** Scopes granted to every token issued by the dummy login. */
    static final String DEFAULT_SCOPE = "properties:read properties:write";

    /** Upper bound on inbound bearer-token size (see parse()). */
    private static final int MAX_TOKEN_LENGTH = 2048;

    private final AppProperties.Jwt config;
    private final SecretKey signingKey;

    public JwtService(AppProperties appProperties) {
        this.config = appProperties.jwt();
        byte[] secretBytes = config.secret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            // Fail fast with an actionable message instead of a cryptic
            // jjwt WeakKeyException at first login.
            throw new IllegalStateException(
                    "app.jwt.secret must be at least 32 characters for HS256; "
                            + "set JWT_SECRET to a longer value.");
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
    }

    /** Configured token lifetime in seconds (reported by the login response). */
    public long tokenTtlSeconds() {
        return config.ttlSeconds();
    }

    /** Issues a short-lived access token for the given user. */
    public String issueToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plus(Duration.ofSeconds(config.ttlSeconds()));

        var builder = Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .issuer(config.issuer())
                .audience().add(config.audience()).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .claim("preferred_username", user.getUsername())
                .claim("scope", DEFAULT_SCOPE)
                .claim("role", user.getRole().name());

        if (user.getEmail() != null) {
            builder.claim("email", user.getEmail());
        }

        return builder.signWith(signingKey, Jwts.SIG.HS256).compact();
    }

    /**
     * Parses and validates a token (signature, issuer, audience, expiry).
     *
     * @throws JwtValidationException if the token is invalid in any way.
     */
    public JwtClaims parse(String token) {
        // CVE-2026-142242 / GHSA-j78m-9g88-c867 mitigation (jjwt 0.12.6,
        // no fixed release published yet): jjwt's parser runs JWE header
        // parsing and decompression setup before rejecting malformed input,
        // so a crafted token can trigger unbounded decompression (DoS).
        // This service only ever issues HS256 JWS compact tokens — exactly
        // three non-empty dot-separated segments, well under 2 KB — so
        // anything else is rejected before jjwt sees it.
        if (token == null || token.length() > MAX_TOKEN_LENGTH || !isJwsCompact(token)) {
            throw new JwtValidationException("Bearer token is invalid or expired.");
        }
        try {
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(config.issuer())
                    .requireAudience(config.audience())
                    .build()
                    .parseSignedClaims(token);

            Claims claims = jws.getPayload();
            return new JwtClaims(
                    claims.getSubject(),
                    claims.get("preferred_username", String.class),
                    claims.get("email", String.class),
                    claims.get("scope", String.class),
                    claims.get("role", String.class),
                    claims.getIssuedAt().toInstant(),
                    claims.getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException e) {
            throw new JwtValidationException("Bearer token is invalid or expired.");
        }
    }

    /**
     * True when the token is JWS compact form: three non-empty
     * dot-separated segments. JWE tokens (five segments) are never
     * legitimate here — see the guard in {@link #parse(String)}.
     */
    private static boolean isJwsCompact(String token) {
        String[] segments = token.split("\\.", -1);
        return segments.length == 3
                && !segments[0].isEmpty()
                && !segments[1].isEmpty()
                && !segments[2].isEmpty();
    }
}
