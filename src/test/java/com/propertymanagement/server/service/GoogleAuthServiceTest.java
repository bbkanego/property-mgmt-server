package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.config.AppProperties;
import com.propertymanagement.server.config.GoogleProperties;
import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.repository.UserRepository;
import com.propertymanagement.server.security.JwtClaims;
import com.propertymanagement.server.security.JwtService;
import com.propertymanagement.server.web.dto.GoogleAuthorizeResponse;
import com.propertymanagement.server.web.dto.LoginResponse;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-32b";

    @Mock
    UserRepository userRepository;

    BCryptPasswordEncoder encoder;
    JwtService jwtService;
    GoogleProperties properties;
    GoogleAuthService googleAuthService;

    /** Stands in for Google's token/userinfo endpoints (real HTTP, no network). */
    HttpServer mockGoogle;
    /** Authorization header the mock userinfo endpoint last received. */
    AtomicReference<String> userInfoAuthHeader = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder();
        jwtService = new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, "property-management-server", "property-management-client", 3600),
                new AppProperties.Cors(List.of())));
        properties = new GoogleProperties(
                "test-client-id", "test-client-secret", "http://localhost:4300/auth/google/callback",
                "https://accounts.example.com/o/oauth2/v2/auth",
                "https://token.example.com/token", "https://userinfo.example.com/userinfo");
        googleAuthService = new GoogleAuthService(
                properties, userRepository, encoder, jwtService, RestClient.builder());
    }

    /**
     * A spy whose Google HTTP exchange is stubbed, so account-matching tests
     * can focus on find-or-create logic without a token endpoint.
     */
    private GoogleAuthService stubbedExchange(GoogleProfile profile) {
        GoogleAuthService service = spy(new GoogleAuthService(
                properties, userRepository, encoder, jwtService, RestClient.builder()));
        doReturn(profile).when(service).exchangeCode(any());
        return service;
    }

    @Test
    void authorizeBuildsGoogleUrlAndRegistersFreshState() {
        GoogleAuthorizeResponse first = googleAuthService.authorize();
        GoogleAuthorizeResponse second = googleAuthService.authorize();

        assertThat(first.url()).startsWith(properties.authorizationUri());
        assertThat(first.url()).contains("response_type=code");
        assertThat(first.url()).contains("client_id=test-client-id");
        assertThat(first.url()).contains("redirect_uri=");
        assertThat(first.url()).contains("scope=openid");
        assertThat(first.url()).contains("state=" + first.state());
        // State tokens are 32 random bytes, base64url without padding.
        assertThat(first.state()).hasSize(43).doesNotContain("+", "/", "=");
        assertThat(second.state()).isNotEqualTo(first.state());
    }

    @Test
    void authorizeWithoutGoogleCredentialsIsRejected() {
        GoogleProperties unconfigured = new GoogleProperties(
                "", "test-client-secret", properties.redirectUri(),
                properties.authorizationUri(), properties.tokenUri(), properties.userInfoUri());
        GoogleAuthService service = new GoogleAuthService(
                unconfigured, userRepository, encoder, jwtService, RestClient.builder());

        assertThatThrownBy(service::authorize)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("not configured");
    }

    @Test
    void callbackWithUnknownStateIsRejected() {
        assertThatThrownBy(() -> googleAuthService.completeSignIn("code", "never-issued"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("expired or was already used");
    }

    @Test
    void callbackStateIsSingleUse() {
        GoogleAuthService service = stubbedExchange(new GoogleProfile("google-sub", "jane@example.com"));
        GoogleAuthorizeResponse started = service.authorize();

        // Existing account so the first callback succeeds without extra stubbing.
        when(userRepository.findByEmailIgnoreCase("jane@example.com"))
                .thenReturn(Optional.of(existingUser("jane.doe", "jane@example.com", 42L)));

        LoginResponse first = service.completeSignIn("code", started.state());
        assertThat(first.accessToken()).isNotBlank();

        // The state is redeemed: replaying it (same code, same state) is rejected.
        assertThatThrownBy(() -> service.completeSignIn("code", started.state()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("expired or was already used");
    }

    @Test
    void callbackWithExpiredStateIsRejected() {
        @SuppressWarnings("unchecked")
        Map<String, Instant> pendingStates =
                (Map<String, Instant>) ReflectionTestUtils.getField(googleAuthService, "pendingStates");
        pendingStates.put("stale-state", Instant.now().minusSeconds(1));

        assertThatThrownBy(() -> googleAuthService.completeSignIn("code", "stale-state"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("expired or was already used");
    }

    @Test
    void callbackProvisionsNewApplicantAccount() {
        GoogleAuthService service = stubbedExchange(new GoogleProfile("google-sub", "jane.doe@example.com"));
        when(userRepository.findByEmailIgnoreCase("jane.doe@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("jane.doe")).thenReturn(Optional.empty());
        stubSaveReturnsArgument();

        LoginResponse response = service.completeSignIn("code", authorizedState(service));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User created = saved.getValue();

        assertThat(created.getUsername()).isEqualTo("jane.doe");
        assertThat(created.getEmail()).isEqualTo("jane.doe@example.com");
        assertThat(created.getRole()).isEqualTo(Role.APPLICANT);
        // Password is random and never known to us; only its BCrypt hash is stored.
        assertThat(created.getPasswordHash()).startsWith("$2");

        // The response is the app's own JWT, signed for the new account.
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600);
        JwtClaims claims = jwtService.parse(response.accessToken());
        assertThat(claims.username()).isEqualTo("jane.doe");
        assertThat(claims.role()).isEqualTo("APPLICANT");
    }

    @Test
    void callbackMatchesExistingUserIgnoringEmailCase() {
        // Google lower-cases the address; the stored one may differ in case.
        GoogleAuthService service = stubbedExchange(new GoogleProfile("google-sub", "jane@example.com"));
        when(userRepository.findByEmailIgnoreCase("jane@example.com"))
                .thenReturn(Optional.of(existingUser("jane.doe", "Jane.Doe@Example.com", 42L)));

        LoginResponse response = service.completeSignIn("code", authorizedState(service));

        verify(userRepository, never()).save(any());
        JwtClaims claims = jwtService.parse(response.accessToken());
        assertThat(claims.subject()).isEqualTo("42");
        assertThat(claims.username()).isEqualTo("jane.doe");
    }

    @Test
    void usernameCollisionGetsNumericSuffix() {
        GoogleAuthService service = stubbedExchange(new GoogleProfile("google-sub", "jane.doe@example.com"));
        when(userRepository.findByEmailIgnoreCase("jane.doe@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("jane.doe")).thenReturn(Optional.of(existingUser("jane.doe", null, 1L)));
        when(userRepository.findByUsername("jane.doe-2")).thenReturn(Optional.empty());
        stubSaveReturnsArgument();

        service.completeSignIn("code", authorizedState(service));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("jane.doe-2");
    }

    @Test
    void shortLocalPartGetsMinimumLengthUsername() {
        // "jo" is below the 3-character floor registration enforces too.
        GoogleAuthService service = stubbedExchange(new GoogleProfile("google-sub", "jo@example.com"));
        when(userRepository.findByEmailIgnoreCase("jo@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("user.jo")).thenReturn(Optional.empty());
        stubSaveReturnsArgument();

        service.completeSignIn("code", authorizedState(service));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("user.jo");
    }

    @Test
    void userInfoWithoutEmailIsRejected() {
        GoogleAuthService service = stubbedExchange(new GoogleProfile("google-sub", null));

        assertThatThrownBy(() -> service.completeSignIn("code", authorizedState(service)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("did not provide");
    }

    // ---------------------------------------------------------------------
    // exchangeCode: real HTTP against a local stand-in for Google, covering
    // the RestClient form-post, the userinfo call, and failure mapping.
    // ---------------------------------------------------------------------

    @Test
    void exchangeCodePostsFormAndReadsUserInfo() throws Exception {
        startMockGoogle("""
                {"access_token":"google-access-token","token_type":"Bearer","expires_in":3600}""",
                """
                {"sub":"google-sub","email":"jane@example.com"}""");
        GoogleProperties httpProperties = new GoogleProperties(
                "test-client-id", "test-client-secret", properties.redirectUri(),
                properties.authorizationUri(), mockGoogleUri("/token"), mockGoogleUri("/userinfo"));
        GoogleAuthService service = new GoogleAuthService(
                httpProperties, userRepository, encoder, jwtService, RestClient.builder());

        GoogleProfile profile = service.exchangeCode("the-code");

        assertThat(profile.subject()).isEqualTo("google-sub");
        assertThat(profile.email()).isEqualTo("jane@example.com");
        // The userinfo call must carry the access token as a bearer header.
        assertThat(userInfoAuthHeader.get()).isEqualTo("Bearer google-access-token");
    }

    @Test
    void tokenEndpointFailureIsReportedAsGoogleFailure() throws Exception {
        // 400 at the token endpoint: Google rejected the code/credentials.
        startMockGoogle("{\"error\":\"invalid_grant\"}", "{\"sub\":\"x\",\"email\":\"x@y.z\"}");
        GoogleProperties httpProperties = new GoogleProperties(
                "test-client-id", "test-client-secret", properties.redirectUri(),
                properties.authorizationUri(), mockGoogleUri("/token"), mockGoogleUri("/userinfo"));
        GoogleAuthService service = new GoogleAuthService(
                httpProperties, userRepository, encoder, jwtService, RestClient.builder());

        assertThatThrownBy(() -> service.exchangeCode("bad-code"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Google could not complete");
    }

    @Test
    void userInfoEndpointFailureIsReportedAsGoogleFailure() throws Exception {
        // Token endpoint OK, userinfo rejects: still a clean 400-style failure.
        startMockGoogle("{\"access_token\":\"google-access-token\"}", "{\"error\":\"invalid_token\"}");
        GoogleProperties httpProperties = new GoogleProperties(
                "test-client-id", "test-client-secret", properties.redirectUri(),
                properties.authorizationUri(), mockGoogleUri("/token"), mockGoogleUri("/userinfo"));
        GoogleAuthService service = new GoogleAuthService(
                httpProperties, userRepository, encoder, jwtService, RestClient.builder());

        assertThatThrownBy(() -> service.exchangeCode("code"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Google could not complete");
    }

    // ---------------------------------------------------------------------
    // Helpers.
    // ---------------------------------------------------------------------

    /**
     * Authorizes on the same service instance that will redeem the state —
     * each GoogleAuthService holds its own pending-state map.
     */
    private String authorizedState(GoogleAuthService service) {
        return service.authorize().state();
    }

    /** Makes the mocked save() hand back the entity, as JPA would. */
    private void stubSaveReturnsArgument() {
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private User existingUser(String username, String email, long id) {
        User user = new User(username, email, encoder.encode("some-password"), Role.ADMIN);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private String mockGoogleUri(String path) {
        return "http://127.0.0.1:" + mockGoogle.getAddress().getPort() + path;
    }

    /**
     * Spins up a JDK HttpServer that answers any POST/GET under the given
     * paths with fixed JSON; token responses are 200 unless they are an error
     * payload, userinfo responses mirror Google's status behavior.
     */
    private void startMockGoogle(String tokenBody, String userInfoBody) throws IOException {
        mockGoogle = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        userInfoAuthHeader.set(null);
        mockGoogle.createContext("/token", exchange -> {
            byte[] body = tokenBody.getBytes(StandardCharsets.UTF_8);
            boolean error = tokenBody.contains("error");
            exchange.getResponseHeaders().add("Content-Type", MediaType.APPLICATION_JSON_VALUE);
            exchange.sendResponseHeaders(error ? 400 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        mockGoogle.createContext("/userinfo", exchange -> {
            userInfoAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = userInfoBody.getBytes(StandardCharsets.UTF_8);
            boolean error = userInfoBody.contains("error");
            exchange.getResponseHeaders().add("Content-Type", MediaType.APPLICATION_JSON_VALUE);
            exchange.sendResponseHeaders(error ? 401 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        mockGoogle.start();
    }

    @AfterEach
    void tearDown() {
        if (mockGoogle != null) {
            mockGoogle.stop(0);
        }
    }
}
