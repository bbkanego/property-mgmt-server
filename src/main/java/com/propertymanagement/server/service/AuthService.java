package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.exception.InvalidCredentialsException;
import com.propertymanagement.server.repository.UserRepository;
import com.propertymanagement.server.security.JwtService;
import com.propertymanagement.server.web.dto.LoginRequest;
import com.propertymanagement.server.web.dto.LoginResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Login flow.
 *
 * Verifies the submitted credentials against the users table (BCrypt), then
 * issues a short-lived JWT via JwtService. Unknown users and wrong passwords
 * produce the same error (InvalidCredentialsException) so valid usernames
 * cannot be enumerated.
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

    private long jwtTokenTtlSeconds() {
        // JwtService owns the configured TTL; expose it through the response.
        return jwtService.tokenTtlSeconds();
    }
}
