package com.propertymanagement.server.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.propertymanagement.server.domain.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Bearer-token authentication filter.
 *
 * Not a component-scanned bean on purpose: the filter chain in SecurityConfig
 * constructs it and adds it to the Spring Security chain, so it runs exactly
 * once per request (a Filter bean would also be auto-registered with the
 * servlet container, running twice).
 *
 * Every request under /api/** except the public endpoints below must carry
 * "Authorization: Bearer <token>". Paths are matched on the servlet path
 * (request URI minus the server context path, currently /propmax), so the
 * rules below keep working whatever the context path is. On success the
 * decoded claims are attached to the request as an attribute (key
 * {@link #CLAIMS_ATTRIBUTE}) for controllers, and the account role becomes a
 * ROLE_&lt;ROLE&gt; authority in the SecurityContext for @PreAuthorize.
 * On failure a 401 JSON error is returned, matching the error contract the
 * UI already handles:
 *
 *   { "error": "unauthorized" | "invalid_token", "message": "..." }
 *
 * Public endpoints (no token required):
 *   - POST /api/auth/login
 *   - POST /api/auth/register
 *   - GET  /api/health
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Request attribute key holding the validated {@link JwtClaims}. */
    public static final String CLAIMS_ATTRIBUTE = "jwt.claims";

    private static final String API_PREFIX = "/api/";
    private static final Set<String> PUBLIC_PATHS =
            Set.of("/api/auth/login", "/api/auth/register",
                    "/api/auth/google/authorize", "/api/auth/google/callback",
                    "/api/health");

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // Strip the server context path (/propmax) so API_PREFIX and
        // PUBLIC_PATHS stay valid no matter what it is set to.
        String path = stripContextPath(request);

        // Outside /api or a public endpoint: nothing to authenticate.
        if (!path.startsWith(API_PREFIX) || PUBLIC_PATHS.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "unauthorized",
                    "Missing bearer token. Call this endpoint with \"Authorization: Bearer <token>\".");
            return;
        }

        String token = header.substring("Bearer ".length()).trim();
        try {
            JwtClaims claims = jwtService.parse(token);
            // Tokens issued before the role claim existed carry no role.
            // Normalize once, at the authentication boundary, so the request
            // attribute (and thus GET /api/me) and the SecurityContext both
            // see the same least-privileged default — VIEWER, the users
            // table's column default — instead of diverging.
            if (claims.role() == null) {
                claims = new JwtClaims(claims.subject(), claims.username(),
                        claims.email(), claims.scope(), Role.VIEWER.name(),
                        claims.issuedAt(), claims.expiresAt());
            }
            request.setAttribute(CLAIMS_ATTRIBUTE, claims);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(toAuthentication(claims));
            SecurityContextHolder.setContext(context);
            filterChain.doFilter(request, response);
        } catch (JwtValidationException e) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "invalid_token",
                    "Bearer token is invalid or expired.");
        }
    }

    /**
     * Bridges the token's (already normalized) role into the Spring Security
     * chain as a ROLE_&lt;ROLE&gt; authority. The null-role fallback lives in
     * doFilterInternal, so every claims object reaching here has a role.
     */
    private static UsernamePasswordAuthenticationToken toAuthentication(JwtClaims claims) {
        return new UsernamePasswordAuthenticationToken(
                claims.username(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + claims.role())));
    }

    /** Request URI with the servlet context path removed (if any). */
    private static String stripContextPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath == null || contextPath.isEmpty() || !uri.startsWith(contextPath)) {
            return uri;
        }
        return uri.substring(contextPath.length());
    }

    private void writeError(HttpServletResponse response, int status, String error, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write(objectMapper.writeValueAsString(Map.of("error", error, "message", message)));
    }
}
