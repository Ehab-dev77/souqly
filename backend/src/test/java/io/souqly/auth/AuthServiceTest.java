package io.souqly.auth;

import io.souqly.auth.dto.LoginRequest;
import io.souqly.auth.dto.RegisterRequest;
import io.souqly.shared.error.ConflictException;
import io.souqly.shared.error.TooManyRequestsException;
import io.souqly.shared.error.UnauthenticatedException;
import io.souqly.shared.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The paths that only a race, a stopwatch or a flood of attempts reaches, so they are pinned
 * down without a database. The rest of sign-up and sign-in is covered end to end by {@link AuthControllerIT}.
 */
class AuthServiceTest {

    private static final String DUMMY_HASH = "$2a$12$dummy";

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JwtService jwt = mock(JwtService.class);
    private final LoginThrottle throttle = mock(LoginThrottle.class);

    private AuthService service() {
        // The constructor's only encode() call is the one that makes the dummy hash.
        when(encoder.encode(anyString())).thenReturn(DUMMY_HASH);
        return new AuthService(users, encoder, jwt, throttle);
    }

    @Test
    @DisplayName("an unknown address still pays for a password check, so timing reveals nothing")
    void unknownEmailRunsAPasswordCheck() {
        AuthService service = service();
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(
                new LoginRequest("nobody@example.com", "guess1234"), "203.0.113.7"))
                .isInstanceOfSatisfying(UnauthenticatedException.class,
                        e -> assertThat(e.getCode()).isEqualTo("INVALID_CREDENTIALS"));

        verify(encoder).matches("guess1234", DUMMY_HASH);
        verify(throttle).recordFailure("nobody@example.com", "203.0.113.7");
    }

    @Test
    @DisplayName("over the limit, sign-in is refused before the account is looked up or hashed")
    void throttledAttemptCostsNothing() {
        AuthService service = service();
        doThrow(new TooManyRequestsException("TOO_MANY_LOGIN_ATTEMPTS", "wait", 600))
                .when(throttle).check("ahmed@example.com", "203.0.113.7");

        assertThatThrownBy(() -> service.login(
                new LoginRequest(" Ahmed@Example.com ", "SecurePass123"), "203.0.113.7"))
                .isInstanceOf(TooManyRequestsException.class);

        verify(users, never()).findByEmailIgnoreCase(anyString());
        verify(encoder, never()).matches(anyString(), anyString());
    }

    @Test
    @DisplayName("losing a sign-up race for the same address is a 409, not a 500")
    void concurrentSignUpIsAConflict() {
        AuthService service = service();
        // Both requests passed the existence check; the unique index rejects the second insert.
        when(users.existsByEmailIgnoreCase("ahmed@example.com")).thenReturn(false);
        when(users.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("ux_users_email_lower"));

        assertThatThrownBy(() -> service.register(new RegisterRequest(
                "Ahmed@Example.com", "SecurePass123", "Ahmed", "01012345678")))
                .isInstanceOfSatisfying(ConflictException.class,
                        e -> assertThat(e.getCode()).isEqualTo("EMAIL_TAKEN"));
    }
}
