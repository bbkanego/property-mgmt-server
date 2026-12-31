package com.propertymanagement.server.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.propertymanagement.server.config.AppProperties;
import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.User;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-32b";
    private static final String ISSUER = "property-management-server";
    private static final String AUDIENCE = "property-management-client";

    private JwtService jwtService(long ttlSeconds) {
        return new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, ISSUER, AUDIENCE, ttlSeconds),
                new AppProperties.Cors(List.of("http://localhost:4200"))));
    }

    private JwtService jwtServiceWithAudience(String audience, long ttlSeconds) {
        return new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, ISSUER, audience, ttlSeconds),
                new AppProperties.Cors(List.of())));
    }

    /** A user as it exists after persistence (id assigned, email present). */
    private User sampleUser() {
        User user = new User("admin", "admin@example.com", "irrelevant-hash");
        ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }

    @Test
    void issuedTokenRoundTripsAllClaims() {
        JwtClaims claims = jwtService(3600).parse(jwtService(3600).issueToken(sampleUser()));

        assertThat(claims.subject()).isEqualTo("1");
        assertThat(claims.username()).isEqualTo("admin");
        assertThat(claims.email()).isEqualTo("admin@example.com");
        assertThat(claims.scope()).isEqualTo(JwtService.DEFAULT_SCOPE);
        assertThat(claims.role()).isEqualTo("VIEWER");
        assertThat(claims.expiresAt()).isAfter(claims.issuedAt());
    }

    @Test
    void nonDefaultRoleRoundTrips() {
        User applicant = new User("applicant", "applicant@example.com", "irrelevant-hash", Role.APPLICANT);
        ReflectionTestUtils.setField(applicant, "id", 4L);

        JwtClaims claims = jwtService(3600).parse(jwtService(3600).issueToken(applicant));

        assertThat(claims.role()).isEqualTo("APPLICANT");
        assertThat(claims.subject()).isEqualTo("4");
    }

    @Test
    void userWithoutEmailOmitsEmailClaim() {
        User user = new User("viewer", null, "irrelevant-hash");
        ReflectionTestUtils.setField(user, "id", 3L);

        JwtClaims claims = jwtService(3600).parse(jwtService(3600).issueToken(user));

        assertThat(claims.email()).isNull();
        assertThat(claims.subject()).isEqualTo("3");
    }

    @Test
    void expiredTokenIsRejected() throws InterruptedException {
        String token = jwtService(0).issueToken(sampleUser());
        Thread.sleep(10); // ensure "now" passes the expiry timestamp

        assertThatThrownBy(() -> jwtService(3600).parse(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tamperedSignatureIsRejected() {
        String token = jwtService(3600).issueToken(sampleUser());
        String[] parts = token.split("\\.");
        String tamperedSignature = parts[2].startsWith("A")
                ? "B" + parts[2].substring(1)
                : "A" + parts[2];

        assertThatThrownBy(() -> jwtService(3600).parse(parts[0] + "." + parts[1] + "." + tamperedSignature))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tokenForOtherAudienceIsRejected() {
        String token = jwtServiceWithAudience("some-other-audience", 3600).issueToken(sampleUser());

        assertThatThrownBy(() -> jwtService(3600).parse(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtService(new AppProperties(
                new AppProperties.Jwt("too-short", ISSUER, AUDIENCE, 3600),
                new AppProperties.Cors(List.of()))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }

    @Test
    void jweShapedTokenIsRejectedWithoutReachingTheParser() {
        // CVE-2026-142242 mitigation: this service only issues JWS tokens
        // (three segments). A five-segment (JWE compact) token must be
        // rejected by the shape guard before jjwt's parser — which has an
        // unbounded JWE decompression DoS in 0.12.6 with no fixed release
        // yet — ever sees it.
        String jweShaped = "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0."
                + "eyJhbGciOiJIUzI1NiJ9.cipher-tag.iv.ciphertext";

        assertThatThrownBy(() -> jwtService(3600).parse(jweShaped))
                .isInstanceOf(JwtValidationException.class)
                .hasMessage("Bearer token is invalid or expired.");
    }

    @Test
    void oversizedTokenIsRejected() {
        // Three segments (JWS-shaped) but far beyond MAX_TOKEN_LENGTH:
        // rejected up front so no unbounded work happens in the parser.
        String oversized = "a".repeat(1024) + "." + "b".repeat(1024) + "." + "c".repeat(1024);

        assertThatThrownBy(() -> jwtService(3600).parse(oversized))
                .isInstanceOf(JwtValidationException.class)
                .hasMessage("Bearer token is invalid or expired.");
    }

    @Test
    void malformedCompactTokensAreRejected() {
        assertThatThrownBy(() -> jwtService(3600).parse("not-a-token"))
                .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> jwtService(3600).parse("header.payload."))
                .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> jwtService(3600).parse(""))
                .isInstanceOf(JwtValidationException.class);
    }
}
