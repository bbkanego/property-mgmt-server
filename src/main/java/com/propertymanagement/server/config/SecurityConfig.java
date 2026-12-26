package com.propertymanagement.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.propertymanagement.server.security.JwtAuthenticationFilter;
import com.propertymanagement.server.security.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * The Spring Security filter chain.
 *
 * Authentication is stateless and custom: JwtAuthenticationFilter validates
 * the HS256 bearer token (issued by JwtService via POST /api/auth/login) and
 * populates the SecurityContext with a ROLE_&lt;ROLE&gt; authority. It is
 * constructed here — not component-scanned — so the container doesn't also
 * auto-register it as a servlet filter (that would run it twice).
 *
 * Authorization is method-level (@EnableMethodSecurity + @PreAuthorize on
 * controllers/services); the chain itself only separates public endpoints
 * from everything else:
 *
 *   - public: POST /api/auth/login, POST /api/auth/register,
 *     GET /api/auth/google/authorize, POST /api/auth/google/callback,
 *     GET /api/health, the springdoc docs (served outside the /api/**
 *     prefix, so they must be listed explicitly)
 *   - /api/**: any authenticated principal
 *   - anything else: permitted (no handlers exist outside /api and the docs)
 *
 * CSRF is disabled (stateless API, no browser session cookies) and CORS uses
 * the CorsConfigurationSource bean from CorsConfig (direct browser access;
 * the normal deployment goes through the BFF on :3000).
 *
 * The 401 JSON contract ({"error":"unauthorized"|"invalid_token", ...}) is
 * produced by the filter itself, before the chain's authorization decisions;
 * role denials surface as 403 {"error":"forbidden", ...} via
 * GlobalExceptionHandler.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
                                            ObjectMapper objectMapper) throws Exception {
        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(jwtService, objectMapper);

        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/register",
                                "/api/auth/google/authorize", "/api/auth/google/callback",
                                "/api/health").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
