package com.propertymanagement.server.web;

import com.propertymanagement.server.service.GoogleAuthService;
import com.propertymanagement.server.web.dto.GoogleAuthorizeResponse;
import com.propertymanagement.server.web.dto.GoogleCallbackRequest;
import com.propertymanagement.server.web.dto.LoginResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Sign in with Google" endpoints — the authorization-code flow, owned
 * end to end by the backend so the OAuth client secret never reaches the
 * browser (contrast the password endpoints in AuthController).
 *
 * GET  /api/auth/google/authorize — issues a single-use state token and
 *      returns the Google authorization URL for the client to redirect to.
 * POST /api/auth/google/callback — verifies the state, exchanges the
 *      authorization code, matches or provisions the account by email,
 *      and returns the app's own JWT in the same LoginResponse shape as
 *      login/register, so the client signs the user in unchanged.
 */
@RestController
@RequestMapping("/api/auth/google")
public class GoogleAuthController {

    private final GoogleAuthService googleAuthService;

    public GoogleAuthController(GoogleAuthService googleAuthService) {
        this.googleAuthService = googleAuthService;
    }

    @GetMapping("/authorize")
    public GoogleAuthorizeResponse authorize() {
        return googleAuthService.authorize();
    }

    @PostMapping("/callback")
    public LoginResponse callback(@Valid @RequestBody GoogleCallbackRequest request) {
        return googleAuthService.completeSignIn(request.code(), request.state());
    }
}