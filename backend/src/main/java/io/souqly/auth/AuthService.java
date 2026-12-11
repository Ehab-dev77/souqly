package io.souqly.auth;

import io.souqly.auth.dto.AuthResponse;
import io.souqly.auth.dto.LoginRequest;
import io.souqly.auth.dto.RegisterRequest;
import io.souqly.auth.dto.UpdateProfileRequest;
import io.souqly.shared.error.ConflictException;
import io.souqly.shared.error.ForbiddenException;
import io.souqly.shared.error.NotFoundException;
import io.souqly.shared.error.UnauthenticatedException;
import io.souqly.shared.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalise(request.email());

        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("EMAIL_TAKEN", "An account already exists for " + email);
        }

        User user = users.save(User.register(
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim(),
                blankToNull(request.phone())));

        log.info("Registered user {}", user.getId());
        return tokenFor(user);
    }

    /**
     * Verifies credentials.
     *
     * <p>An unknown email and a wrong password produce the same message on purpose, so the
     * endpoint cannot be used to find out which addresses have accounts.
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(normalise(request.email()))
                .orElseThrow(AuthService::badCredentials);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.info("Failed login for user {}", user.getId());
            throw badCredentials();
        }
        if (!user.isEnabled()) {
            throw new ForbiddenException("ACCOUNT_DISABLED", "This account has been disabled");
        }
        return tokenFor(user);
    }

    @Transactional
    public AuthResponse.Account updateProfile(Long userId, UpdateProfileRequest request) {
        User user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "Account not found"));

        user.updateProfile(request.displayName().trim(), blankToNull(request.phone()));
        return account(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse.Account currentAccount(Long userId) {
        return users.findById(userId)
                .map(AuthService::account)
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "Account not found"));
    }

    private AuthResponse tokenFor(User user) {
        String token = jwtService.issue(
                user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name());
        return new AuthResponse(token, "Bearer", jwtService.ttlSeconds(), account(user));
    }

    private static AuthResponse.Account account(User user) {
        return new AuthResponse.Account(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getPhone(), user.getRole().name());
    }

    private static UnauthenticatedException badCredentials() {
        return new UnauthenticatedException("INVALID_CREDENTIALS", "Email or password is incorrect");
    }

    private String normalise(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
