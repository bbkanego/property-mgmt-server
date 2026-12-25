package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidCredentialsException;
import com.propertymanagement.server.repository.UserRepository;
import com.propertymanagement.server.security.JwtService;
import com.propertymanagement.server.web.dto.LoginRequest;
import com.propertymanagement.server.web.dto.LoginResponse;
import com.propertymanagement.server.web.dto.RegisterRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Login and self-service registration.
 *
 * Verifies the submitted credentials against the users table (BCrypt), then
 * issues a short-lived JWT via JwtService. Unknown users and wrong passwords
 * produce the same error (InvalidCredentialsException) so valid usernames
 * cannot be enumerated.
 *
 * register() creates brand-new APPLICANT accounts and signs them in with the
 * same token shape login() returns, so a new applicant can go straight from
 * the form to filing applications. Staff roles (ADMIN/MANAGER/VIEWER) are
 * never self-serviceable — they are provisioned by an administrator.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);

        String accessToken = jwtService.issueToken(user);
        return new LoginResponse(accessToken, "Bearer", jwtTokenTtlSeconds());
    }

    /**
     * Creates an APPLICANT-role account and returns a signed-in token for it
     * (the client stores the token exactly as it would after login). The
     * password is BCrypt-hashed before storage, never persisted in plaintext.
     *
     * Duplicate usernames or emails surface as ConflictException (HTTP 409)
     * with an actionable message; the unique indexes are the ultimate
     * arbiter if two registrations race.
     */
    public LoginResponse register(RegisterRequest request) {
        if (userRepository.findByUsername(request.username()).isPresent()) {
            throw new ConflictException("That username is already taken.");
        }
        if (request.email() != null && !request.email().isBlank()
                && userRepository.existsByEmail(request.email())) {
            throw new ConflictException("That email is already registered.");
        }

        String email = request.email() == null || request.email().isBlank() ? null : request.email();
        User user = new User(
                request.username(), email, passwordEncoder.encode(request.password()), Role.APPLICANT);
        user = userRepository.save(user);

        String accessToken = jwtService.issueToken(user);
        return new LoginResponse(accessToken, "Bearer", jwtTokenTtlSeconds());
    }

    private long jwtTokenTtlSeconds() {
        // JwtService owns the configured TTL; expose it through the response.
        return jwtService.tokenTtlSeconds();
    }
}
