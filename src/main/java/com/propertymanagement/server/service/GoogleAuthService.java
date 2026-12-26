package com.propertymanagement.server.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.propertymanagement.server.config.GoogleProperties;
import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.repository.UserRepository;
import com.propertymanagement.server.security.JwtService;
import com.propertymanagement.server.web.dto.GoogleAuthorizeResponse;
import com.propertymanagement.server.web.dto.LoginResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * "Sign in with Google" — the authorization-code flow, owned end to end by
 * the backend so the client secret never reaches the browser:
 *
 *   1. GET /api/auth/google/authorize — registers a fresh CSRF "state"
 *      token (held here, single-use, short TTL) and returns the Google
 *      authorization URL for the client to redirect the browser to.
 *   2. The user authenticates with Google, which redirects the browser to
 *      the client's callback route carrying ?code&state.
 *   3. POST /api/auth/google/callback — the client posts the code and the
 *      state; this service re-verifies the state (rejecting replays and
 *      expired attempts), exchanges the code at Google's token endpoint,
 *      reads the account's email from the userinfo endpoint, then either
 *      matches an existing user by email or provisions a new APPLICANT
 *      account — and issues the app's own JWT in the same LoginResponse
 *      shape as login/register.
 *
 * The state store is intentionally in-memory: this application runs as a
 * single instance and the TTL keeps the map bounded. Scaling to multiple
 * instances would need a shared store (or a stateless signed state token).
 *
 * Account matching is by email (Google reports addresses lower-cased;
 * stored addresses may differ in case, hence the case-insensitive lookup).
 * The email_verified flag is deliberately not enforced: Google leaves it
 * false for accounts on custom domains, which are still legitimate.
 */
@Service
public class GoogleAuthService {

    /** How long an issued state token stays redeemable. */
    private static final Duration STATE_TTL = Duration.ofMinutes(10);

    private static final SecureRandom RANDOM = new SecureRandom();

    /** OAuth scopes requested: identity plus the email accounts are matched on. */
    private static final String SCOPE = "openid email";

    /** Message shared by every "Google itself failed the exchange" case. */
    private static final String GOOGLE_FAILURE =
            "Google could not complete the sign-in. Please try again.";

    private final GoogleProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RestClient restClient;

    /** Outstanding state tokens mapped to the instant they expire. */
    private final Map<String, Instant> pendingStates = new ConcurrentHashMap<>();

    public GoogleAuthService(GoogleProperties properties, UserRepository userRepository,
            PasswordEncoder passwordEncoder, JwtService jwtService, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.restClient = restClientBuilder.build();
    }

    /**
     * Starts the flow: registers a fresh single-use state token and builds
     * the Google authorization URL the browser must visit.
     *
     * @throws InvalidRequestException when Google credentials are not configured.
     */
    public GoogleAuthorizeResponse authorize() {
        if (!properties.isConfigured()) {
            throw new InvalidRequestException("Google sign-in is not configured on this server.");
        }
        Instant now = Instant.now();
        // Opportunistic cleanup: the map only grows while sign-ins are in flight.
        pendingStates.entrySet().removeIf(entry -> entry.getValue().isBefore(now));

        String state = randomToken();
        pendingStates.put(state, now.plus(STATE_TTL));

        String url = UriComponentsBuilder.fromUriString(properties.authorizationUri())
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.clientId())
                .queryParam("redirect_uri", properties.redirectUri())
                .queryParam("scope", SCOPE)
                .queryParam("state", state)
                .build()
                .encode()
                .toUriString();
        return new GoogleAuthorizeResponse(url, state);
    }

    /**
     * Completes the flow with the code and state from Google's redirect:
     * verifies the state, exchanges the code, finds or provisions the
     * account, and returns a signed-in token for it.
     *
     * @throws InvalidRequestException when the state is unknown/expired/
     *         already used, Google rejects the exchange, or no email came back.
     */
    public LoginResponse completeSignIn(String code, String state) {
        // remove() is atomic: two concurrent callbacks with the same state
        // can only one claim it, so a token is strictly single-use.
        Instant expiry = pendingStates.remove(state);
        if (expiry == null || expiry.isBefore(Instant.now())) {
            throw new InvalidRequestException(
                    "The sign-in request expired or was already used. Please try again from the sign-in page.");
        }

        GoogleProfile profile = exchangeCode(code);
        if (profile.email() == null || profile.email().isBlank() || profile.email().indexOf('@') < 0) {
            throw new InvalidRequestException("Google did not provide a usable email address for this account.");
        }

        User user = findOrCreateUser(profile);
        String accessToken = jwtService.issueToken(user);
        return new LoginResponse(accessToken, "Bearer", jwtService.tokenTtlSeconds());
    }

    /**
     * Exchanges an authorization code at Google's token endpoint and reads
     * the account identity from the userinfo endpoint. Package-private
     * seam so unit tests can stub it (spy) without real HTTP.
     */
    GoogleProfile exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("redirect_uri", properties.redirectUri());

        TokenResponse token;
        try {
            token = restClient.post()
                    .uri(properties.tokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
        } catch (RestClientException e) {
            throw new InvalidRequestException(GOOGLE_FAILURE);
        }
        if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
            throw new InvalidRequestException(GOOGLE_FAILURE);
        }

        UserInfoResponse userInfo;
        try {
            userInfo = restClient.get()
                    .uri(properties.userInfoUri())
                    .header("Authorization", "Bearer " + token.accessToken())
                    .retrieve()
                    .body(UserInfoResponse.class);
        } catch (RestClientException e) {
            throw new InvalidRequestException(GOOGLE_FAILURE);
        }
        if (userInfo == null) {
            throw new InvalidRequestException(GOOGLE_FAILURE);
        }
        return new GoogleProfile(userInfo.subject(), userInfo.email());
    }

    /**
     * Matches the Google account to an existing user by email; otherwise
     * provisions a new APPLICANT account: a username derived from the
     * email's local part (uniquified with a numeric suffix on collision)
     * and an unguessable random password that is only ever stored as a
     * BCrypt hash — Google accounts never sign in with a password.
     */
    private User findOrCreateUser(GoogleProfile profile) {
        String email = profile.email();
        User existing = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (existing != null) {
            return existing;
        }

        String base = deriveUsername(email);
        String username = base;
        int attempt = 1;
        while (userRepository.findByUsername(username).isPresent()) {
            attempt++;
            // Leave room for the "-N" suffix inside the 64-char column.
            username = base.substring(0, Math.min(base.length(), 56)) + "-" + attempt;
        }

        String password = randomPassword();
        return userRepository.save(new User(username, email, passwordEncoder.encode(password), Role.APPLICANT));
    }

    /**
     * Derives a username from the email's local part: lower-cased, keeping
     * only characters usable in usernames, with a length floor and the
     * column's 64-character cap.
     */
    private String deriveUsername(String email) {
        String localPart = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT);
        String cleaned = localPart.replaceAll("[^a-z0-9._-]", "");
        if (cleaned.isEmpty()) {
            cleaned = "google-user";
        }
        if (cleaned.length() > 64) {
            cleaned = cleaned.substring(0, 64);
        }
        if (cleaned.length() < 3) {
            // Keep throwaway-looking names out, mirroring registration's floor.
            cleaned = "user." + cleaned;
        }
        return cleaned;
    }

    /** 32 random bytes, base64url-encoded (unpadded): the state token. */
    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 64 hex characters (32 random bytes): unguessable, within BCrypt's 72-byte input limit. */
    private static String randomPassword() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** The slice of Google's token-endpoint response this flow uses. */
    public record TokenResponse(@JsonProperty("access_token") String accessToken) {
    }

    /** The slice of Google's userinfo-endpoint response this flow uses. */
    public record UserInfoResponse(@JsonProperty("sub") String subject,
            @JsonProperty("email") String email) {
    }
}
