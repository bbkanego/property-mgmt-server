package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.config.AppProperties;
import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidCredentialsException;
import com.propertymanagement.server.repository.UserRepository;
import com.propertymanagement.server.security.JwtService;
import com.propertymanagement.server.web.dto.LoginRequest;
import com.propertymanagement.server.web.dto.LoginResponse;
import com.propertymanagement.server.web.dto.RegisterRequest;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-32b";

    @Mock
    UserRepository userRepository;

    AuthService authService;
    BCryptPasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, "property-management-server", "property-management-client", 3600),
                new AppProperties.Cors(List.of())));
        authService = new AuthService(userRepository, encoder, jwtService);
    }

    private User persistedUser(String username, String email, String rawPassword) {
        User user = new User(username, email, encoder.encode(rawPassword));
        ReflectionTestUtils.setField(user, "id", 42L);
        return user;
    }

    @Test
    void validCredentialsReturnBearerToken() {
        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(persistedUser("admin", "admin@example.com", "admin-password")));

        LoginResponse response = authService.login(new LoginRequest("admin", "admin-password"));

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600);
    }

    @Test
    void wrongPasswordIsRejected() {
        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(persistedUser("admin", "admin@example.com", "admin-password")));

        assertThatThrownBy(() -> authService.login(new LoginRequest("admin", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void unknownUserIsRejected() {
        when(userRepository.findByUsername("nobody")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody", "whatever")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password.");
    }

    @Test
    void unknownUserAndWrongPasswordProduceIdenticalErrors() {
        // Username enumeration guard: both failures are indistinguishable.
        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(persistedUser("admin", "admin@example.com", "admin-password")));

        String wrongPasswordMessage;
        try {
            authService.login(new LoginRequest("admin", "wrong-password"));
            throw new AssertionError("expected InvalidCredentialsException");
        } catch (InvalidCredentialsException e) {
            wrongPasswordMessage = e.getMessage();
        }

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage(wrongPasswordMessage);
    }

    @Test
    void issuedTokenCarriesUserIdentity() {
        User user = persistedUser("manager", "manager@example.com", "manager-password");
        when(userRepository.findByUsername("manager")).thenReturn(Optional.of(user));

        String token = authService.login(new LoginRequest("manager", "manager-password")).accessToken();
        JwtService jwtService = new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, "property-management-server", "property-management-client", 3600),
                new AppProperties.Cors(List.of())));
        var claims = jwtService.parse(token);

        assertThat(claims.subject()).isEqualTo("42");
        assertThat(claims.username()).isEqualTo("manager");
        assertThat(claims.email()).isEqualTo("manager@example.com");
    }

    @Test
    void findByUsernameIsCalledWithSubmittedUsername() {
        when(userRepository.findByUsername(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("Admin", "x")))
                .isInstanceOf(InvalidCredentialsException.class);
        // Repository is queried case-sensitively, exactly as submitted.
        verify(userRepository).findByUsername("Admin");
    }

    /** Mirrors JPA: assigns the generated identity key on insert. */
    private void stubSaveAssigningId() {
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
    }

    @Test
    void registerCreatesApplicantAccountAndSignsItIn() {
        when(userRepository.findByUsername("new.applicant")).thenReturn(Optional.empty());
        stubSaveAssigningId();

        LoginResponse response = authService.register(
                new RegisterRequest("new.applicant", "new.applicant@example.com", "applicant-password"));

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");

        // The issued token carries the new identity — and the APPLICANT role,
        // so the client's guards send it straight to the applications flow.
        JwtService jwtService = new JwtService(new AppProperties(
                new AppProperties.Jwt(SECRET, "property-management-server", "property-management-client", 3600),
                new AppProperties.Cors(List.of())));
        var claims = jwtService.parse(response.accessToken());
        assertThat(claims.subject()).isEqualTo("42");
        assertThat(claims.username()).isEqualTo("new.applicant");
        assertThat(claims.email()).isEqualTo("new.applicant@example.com");
        assertThat(claims.role()).isEqualTo(Role.APPLICANT.name());
    }

    @Test
    void registerStoresBcryptHashNotPlaintextPassword() {
        when(userRepository.findByUsername("new.applicant")).thenReturn(Optional.empty());
        stubSaveAssigningId();

        authService.register(new RegisterRequest("new.applicant", null, "applicant-password"));

        var saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.APPLICANT);
        assertThat(saved.getValue().getEmail()).isNull();
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("applicant-password");
        assertThat(encoder.matches("applicant-password", saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(persistedUser("admin", "admin@example.com", "admin-password")));

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("admin", "admin2@example.com", "another-password")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("That username is already taken.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.findByUsername("new.applicant")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("new.applicant", "admin@example.com", "applicant-password")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("That email is already registered.");
        verify(userRepository, never()).save(any());
    }
}
