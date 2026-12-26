package com.propertymanagement.server.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.service.GoogleAuthService;
import com.propertymanagement.server.web.dto.GoogleAuthorizeResponse;
import com.propertymanagement.server.web.dto.LoginResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class GoogleAuthControllerTest {

    @Mock
    GoogleAuthService googleAuthService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new GoogleAuthController(googleAuthService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void authorizeReturnsUrlAndState() throws Exception {
        when(googleAuthService.authorize())
                .thenReturn(new GoogleAuthorizeResponse("https://accounts.example.com/auth?state=s", "s"));

        mockMvc().perform(get("/api/auth/google/authorize"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://accounts.example.com/auth?state=s"))
                .andExpect(jsonPath("$.state").value("s"));
    }

    @Test
    void authorizeWithoutGoogleCredentialsIsInvalidRequest() throws Exception {
        // The server must fail closed with the standard 400 envelope, not 500.
        when(googleAuthService.authorize())
                .thenThrow(new InvalidRequestException("Google sign-in is not configured on this server."));

        mockMvc().perform(get("/api/auth/google/authorize"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value("Google sign-in is not configured on this server."));
    }

    @Test
    void validCallbackReturnsToken() throws Exception {
        when(googleAuthService.completeSignIn("code", "state"))
                .thenReturn(new LoginResponse("jwt-token", "Bearer", 3600));

        mockMvc().perform(post("/api/auth/google/callback")
                        .contentType("application/json")
                        .content("{\"code\":\"code\",\"state\":\"state\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void callbackWithBlankCodeIsInvalidRequest() throws Exception {
        // Bean-validation rejection happens before the service is touched.
        mockMvc().perform(post("/api/auth/google/callback")
                        .contentType("application/json")
                        .content("{\"code\":\"\",\"state\":\"state\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void callbackWithBlankStateIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/auth/google/callback")
                        .contentType("application/json")
                        .content("{\"code\":\"code\",\"state\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void replayedOrExpiredStateIsInvalidRequest() throws Exception {
        when(googleAuthService.completeSignIn(any(), any()))
                .thenThrow(new InvalidRequestException(
                        "The sign-in request expired or was already used. Please try again from the sign-in page."));

        mockMvc().perform(post("/api/auth/google/callback")
                        .contentType("application/json")
                        .content("{\"code\":\"code\",\"state\":\"state\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }
}
