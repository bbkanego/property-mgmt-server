package com.propertymanagement.server.web;

import com.propertymanagement.server.service.AuthService;
import com.propertymanagement.server.web.dto.LoginRequest;
import com.propertymanagement.server.web.dto.LoginResponse;
import com.propertymanagement.server.web.dto.RegisterRequest;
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
 * POST /api/auth/register — self-service account creation for new
 * applicants: always creates an APPLICANT-role account (staff roles stay
 * administrator-provisioned) and returns a token for it, so the client can
 * sign the new user in and drop them straight into the application flow.
 *
 * Provisioning note: both endpoints are the stand-in for the real OAuth
 * authorization-code flow. When the identity provider lands, these become
 * the token-exchange points (the client redirects to the provider and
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

    @PostMapping("/register")
    public LoginResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }
}
