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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginThrottle loginThrottle;

    /**
     * A hash of a random value nobody knows, made with the real encoder so it carries the same
     * cost factor as every stored hash. Used only to spend the time of a real check.
     */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginThrottle loginThrottle) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginThrottle = loginThrottle;
        this.dummyHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalise(request.email());

        if (users.existsByEmailIgnoreCase(email)) {
            throw emailTaken(email);
        }

        User user;
        try {
            // Flushed here so the unique index on LOWER(email) is checked now, inside this try,
            // rather than at commit where nothing can turn it into a proper answer.
            user = users.saveAndFlush(User.register(
                    email,
                    passwordEncoder.encode(request.password()),
                    request.displayName().trim(),
                    blankToNull(request.phone())));
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups for one address at once: both passed the check above, and the index
            // let only one through. The other gets the same answer it would have had a moment
            // later, not a 500.
            throw emailTaken(email);
        }

        log.info("Registered user {}", user.getId());
        return tokenFor(user);
    }

    /**
     * Verifies credentials.
     *
     * <p>An unknown email and a wrong password produce the same message on purpose, so the
     * endpoint cannot be used to find out which addresses have accounts.
     *
     * <p>Failures are counted per account and per client address, and over the limit the attempt
     * is refused before any lookup or password check — which also keeps a flood of guesses from
     * spending the server's CPU on bcrypt.
     *
     * @param clientAddress the caller's IP, or null when it is not known
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request, String clientAddress) {
        String email = normalise(request.email());
        loginThrottle.check(email, clientAddress);

        User user = users.findByEmailIgnoreCase(email).orElse(null);

        if (user == null) {
            // The same message is not enough on its own: without this, an unknown address is
            // answered in a millisecond and a known one only after a bcrypt check, and the delay
            // gives away which addresses have accounts. Checking against a dummy hash makes the
            // two cost the same.
            passwordEncoder.matches(request.password(), dummyHash);
            loginThrottle.recordFailure(email, clientAddress);
            throw badCredentials();
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.info("Failed login for user {}", user.getId());
            loginThrottle.recordFailure(email, clientAddress);
            throw badCredentials();
        }
        loginThrottle.recordSuccess(email);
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

    private static ConflictException emailTaken(String email) {
        return new ConflictException("EMAIL_TAKEN", "An account already exists for " + email);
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
