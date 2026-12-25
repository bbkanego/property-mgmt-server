package com.propertymanagement.server.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidCredentialsException;
import com.propertymanagement.server.service.AuthService;
import com.propertymanagement.server.web.dto.LoginResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    AuthService authService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void validLoginReturnsToken() throws Exception {
        when(authService.login(any())).thenReturn(new LoginResponse("jwt-token", "Bearer", 3600));

        mockMvc().perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"username\":\"admin\",\"password\":\"admin-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void blankUsernameIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"username\":\"\",\"password\":\"admin-password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void invalidCredentialsReturn401() throws Exception {
        when(authService.login(any())).thenThrow(new InvalidCredentialsException());

        mockMvc().perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_credentials"));
    }

    @Test
    void validRegisterReturnsToken() throws Exception {
        when(authService.register(any())).thenReturn(new LoginResponse("jwt-token", "Bearer", 3600));

        mockMvc().perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"username":"new.applicant","email":"new.applicant@example.com","password":"applicant-password"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void registerWithMissingPasswordIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"username\":\"new.applicant\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void registerWithShortPasswordIsInvalidRequest() throws Exception {
        // Password floor (8 chars) is enforced on the wire, not just in the UI.
        mockMvc().perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"username\":\"new.applicant\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void registerWithMalformedEmailIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"username\":\"new.applicant\",\"email\":\"not-an-email\",\"password\":\"applicant-password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void duplicateRegistrationReturns409() throws Exception {
        when(authService.register(any())).thenThrow(new ConflictException("That username is already taken."));

        mockMvc().perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"username\":\"admin\",\"password\":\"another-password\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"))
                .andExpect(jsonPath("$.message").value("That username is already taken."));
    }
}
