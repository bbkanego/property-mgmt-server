package com.propertymanagement.server.web;

import com.propertymanagement.server.security.JwtAuthenticationFilter;
import com.propertymanagement.server.security.JwtClaims;
import com.propertymanagement.server.web.dto.UserProfileResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard identity endpoint — protected by JwtAuthenticationFilter.
 *
 * GET /api/me — echoes the identity decoded from the bearer token
 *               (the dashboard's "Signed in" card).
 *
 * The properties list moved to PropertyController (same path and response
 * envelope — the client contract is unchanged); it grew write endpoints
 * that didn't belong here.
 */
@RestController
@RequestMapping("/api")
public class DashboardController {

    @GetMapping("/me")
    public UserProfileResponse me(@RequestAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE) JwtClaims claims) {
        return new UserProfileResponse(
                claims.subject(),
                claims.username(),
                claims.email(),
                claims.scope(),
                claims.role(),
                claims.expiresAt().getEpochSecond());
    }
}
