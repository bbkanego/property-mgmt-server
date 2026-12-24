package com.propertymanagement.server.web;

import com.propertymanagement.server.exception.InvalidCredentialsException;
import com.propertymanagement.server.security.JwtValidationException;
import com.propertymanagement.server.service.AuthService;
import com.propertymanagement.server.web.dto.LoginRequest;
import com.propertymanagement.server.web.dto.LoginResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints.
 *
 * POST /api/auth/login — validates username/password against the users table
 * and returns a signed JWT (HS256) that the client sends back as
 * "Authorization: Bearer <token>" on every protected call.
 *
 * Provisioning note: this is the stand-in for the real OAuth
 * authorization-code flow. When the identity provider lands, this endpoint
 * becomes the token-exchange point (the client redirects to the provider and
 * exchanges the authorization code here); the request/response shapes below
 * can stay as they are.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
