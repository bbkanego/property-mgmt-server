package com.propertymanagement.server.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.propertymanagement.server.config.AppProperties;
import com.propertymanagement.server.domain.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-32b";

    JwtService jwtService;
    JwtAuthenticationFilter filter;
    AtomicBoolean chainInvoked;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, "property-management-server", "property-management-client", 3600),
                new AppProperties.Cors(List.of())));
        filter = new JwtAuthenticationFilter(jwtService, new ObjectMapper());
        chainInvoked = new AtomicBoolean(false);
    }

    @AfterEach
    void tearDown() {
        // The filter populates a thread-local SecurityContext; unit tests
        // share the thread, so clear it after each test to avoid bleed-over.
        SecurityContextHolder.clearContext();
    }

    private User sampleUser() {
        User user = new User("admin", "admin@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 7L);
        return user;
    }

    private MockHttpServletResponse run(String uri, String authHeader) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        if (authHeader != null) {
            request.addHeader("Authorization", authHeader);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> chainInvoked.set(true);
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void healthEndpointNeedsNoToken() throws Exception {
        MockHttpServletResponse response = run("/api/health", null);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chainInvoked).isTrue();
    }

    @Test
    void loginEndpointNeedsNoToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> chainInvoked.set(true));

        assertThat(chainInvoked).isTrue();
    }

    @Test
    void registerEndpointNeedsNoToken() throws Exception {
        // Regression guard: SecurityConfig permits this path, but the filter
        // runs before the chain's authorization decisions — if the path were
        // missing from PUBLIC_PATHS, registration would 401 before ever
        // reaching the controller.
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> chainInvoked.set(true));

        assertThat(chainInvoked).isTrue();
    }

    @Test
    void googleEndpointsNeedNoToken() throws Exception {
        // Regression guard (same class of bug as registerEndpointNeedsNoToken):
        // SecurityConfig permits the Google sign-in paths, but the filter runs
        // first — without PUBLIC_PATHS entries the authorize/callback calls
        // would 401 before reaching GoogleAuthController, and no unauthenticated
        // browser could ever complete the flow.
        MockHttpServletRequest authorize = new MockHttpServletRequest("GET", "/api/auth/google/authorize");
        MockHttpServletResponse authorizeResponse = new MockHttpServletResponse();
        filter.doFilter(authorize, authorizeResponse, (req, res) -> chainInvoked.set(true));
        assertThat(chainInvoked).isTrue();

        // The callback carries a body but must also pass unauthenticated.
        chainInvoked.set(false);
        MockHttpServletRequest callback = new MockHttpServletRequest("POST", "/api/auth/google/callback");
        MockHttpServletResponse callbackResponse = new MockHttpServletResponse();
        filter.doFilter(callback, callbackResponse, (req, res) -> chainInvoked.set(true));
        assertThat(chainInvoked).isTrue();
    }

    @Test
    void protectedEndpointWithoutTokenIsUnauthorized() throws Exception {
        MockHttpServletResponse response = run("/api/me", null);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"error\":\"unauthorized\"");
        assertThat(chainInvoked).isFalse();
    }

    @Test
    void nonBearerSchemeIsUnauthorized() throws Exception {
        MockHttpServletResponse response = run("/api/me", "Basic dXNlcjpwYXNz");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"error\":\"unauthorized\"");
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        MockHttpServletResponse response = run("/api/me", "Bearer not-a-jwt");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"error\":\"invalid_token\"");
        assertThat(chainInvoked).isFalse();
    }

    @Test
    void contextPathDoesNotDisableGating() throws Exception {
        // The app is served under /propmax (server.servlet.context-path).
        // The filter matches on the servlet path, so a prefixed URI must
        // still hit the same rules as its context-path-free form.
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/propmax");
        request.setRequestURI("/propmax/api/me");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> chainInvoked.set(true));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"error\":\"unauthorized\"");
        assertThat(chainInvoked).isFalse();
    }

    @Test
    void contextPathPublicEndpointStaysPublic() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/propmax");
        request.setRequestURI("/propmax/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> chainInvoked.set(true));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chainInvoked).isTrue();
    }

    @Test
    void validTokenReachesChainWithClaimsAttached() throws Exception {
        String token = jwtService.issueToken(sampleUser());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> chainInvoked.set(true);
        filter.doFilter(request, response, chain);

        assertThat(chainInvoked).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(request.getAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE))
                .isInstanceOf(JwtClaims.class);
        JwtClaims claims = (JwtClaims) request.getAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE);
        assertThat(claims.subject()).isEqualTo("7");
        assertThat(claims.username()).isEqualTo("admin");
    }

    @Test
    void validTokenPopulatesSecurityContextForTheChain() throws Exception {
        // sampleUser() uses the 3-arg constructor, so its role is the
        // default VIEWER; the chain must see ROLE_VIEWER as the authority.
        String token = jwtService.issueToken(sampleUser());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        List<String> authoritiesSeenByChain = new ArrayList<>();
        Authentication[] seenByChain = new Authentication[1];
        FilterChain chain = (req, res) -> {
            seenByChain[0] = SecurityContextHolder.getContext().getAuthentication();
            seenByChain[0].getAuthorities().forEach(a -> authoritiesSeenByChain.add(a.getAuthority()));
            chainInvoked.set(true);
        };
        filter.doFilter(request, response, chain);

        assertThat(chainInvoked).isTrue();
        assertThat(seenByChain[0].getName()).isEqualTo("admin");
        assertThat(authoritiesSeenByChain).containsExactly("ROLE_VIEWER");
    }

    @Test
    void tokenWithoutRoleClaimDegradesToViewer() throws Exception {
        // Simulates a token issued before the role claim existed: valid
        // signature/issuer/audience/expiry, but no "role" claim. The filter
        // must degrade it to VIEWER (the least-privileged role) rather than
        // deny the session outright or grant broad access.
        Instant now = Instant.now();
        String legacyToken = Jwts.builder()
                .subject("9")
                .issuer("property-management-server")
                .audience().add("property-management-client").and()
                .issuedAt(Date.from(now.minusSeconds(60)))
                .expiration(Date.from(now.plusSeconds(3600)))
                .claim("preferred_username", "legacy-user")
                .claim("scope", JwtService.DEFAULT_SCOPE)
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        request.addHeader("Authorization", "Bearer " + legacyToken);
        MockHttpServletResponse response = new MockHttpServletResponse();

        List<String> authoritiesSeenByChain = new ArrayList<>();
        FilterChain chain = (req, res) -> {
            SecurityContextHolder.getContext().getAuthentication()
                    .getAuthorities()
                    .forEach(a -> authoritiesSeenByChain.add(a.getAuthority()));
            chainInvoked.set(true);
        };
        filter.doFilter(request, response, chain);

        assertThat(chainInvoked).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(authoritiesSeenByChain).containsExactly("ROLE_VIEWER");
    }
}
