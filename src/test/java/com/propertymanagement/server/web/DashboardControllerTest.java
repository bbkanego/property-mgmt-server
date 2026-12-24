package com.propertymanagement.server.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.security.JwtAuthenticationFilter;
import com.propertymanagement.server.security.JwtClaims;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * The dashboard controller now owns only the identity endpoint — the
 * properties list moved to PropertyController (see PropertyControllerTest).
 */
@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new DashboardController())
                .build();
    }

    @Test
    void meReturnsDecodedIdentity() throws Exception {
        Instant expiresAt = Instant.parse("2026-12-20T12:00:00Z");
        JwtClaims claims = new JwtClaims("1", "admin", "admin@example.com",
                "properties:read properties:write", "ADMIN", Instant.now(), expiresAt);

        mockMvc().perform(get("/api/me")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("1"))
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.scope").value("properties:read properties:write"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.expiresAt").value(expiresAt.getEpochSecond()));
    }
}
