package io.souqly.auth;

import io.souqly.shared.error.TooManyRequestsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/**
 * Limits failed sign-ins, counted in Redis so every instance of the API shares the count.
 *
 * <p>Two counters, because the two attacks look different. Guessing one person's password
 * hammers one account from wherever; trying a leaked list of passwords spreads thin across many
 * accounts from a few addresses. A per-account limit alone misses the second, a per-address
 * limit alone misses the first.
 *
 * <p>Only failures count, and a successful sign-in clears that account's counter, so someone who
 * mistypes twice is not penalised. The cost of a per-account limit is that anyone can lock an
 * account out for the window by failing on purpose. With a short window that is an annoyance
 * rather than a takeover, and it is the usual trade.
 *
 * <p>The check and the count are separate commands, so a burst of parallel attempts can overshoot
 * a limit by a few. The limit slows guessing down by orders of magnitude; being exact would not
 * change that.
 */
@Component
public class LoginThrottle {

    private static final Logger log = LoggerFactory.getLogger(LoginThrottle.class);

    /** Public so the test suite can clear the counters between tests. */
    public static final String KEY_PREFIX = "souqly:login-failures:";
    static final int MAX_FAILURES_PER_ACCOUNT = 10;
    /** Higher, because one office or mobile carrier puts many honest people behind one address. */
    static final int MAX_FAILURES_PER_ADDRESS = 50;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final StringRedisTemplate redis;

    public LoginThrottle(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Refuses the attempt before any password is checked when either counter is full.
     *
     * <p>If Redis is unavailable the attempt is allowed: losing the limit for a while is better
     * than nobody being able to sign in.
     *
     * @throws TooManyRequestsException when the account or the address is over its limit
     */
    public void check(String email, String clientAddress) {
        try {
            rejectIfFull(accountKey(email), MAX_FAILURES_PER_ACCOUNT);
            if (clientAddress != null) {
                rejectIfFull(addressKey(clientAddress), MAX_FAILURES_PER_ADDRESS);
            }
        } catch (DataAccessException e) {
            log.warn("Sign-in limit unavailable, allowing the attempt: {}", e.getMessage());
        }
    }

    public void recordFailure(String email, String clientAddress) {
        try {
            increment(accountKey(email));
            if (clientAddress != null) {
                increment(addressKey(clientAddress));
            }
        } catch (DataAccessException e) {
            log.warn("Could not count a failed sign-in: {}", e.getMessage());
        }
    }

    /** The right password clears the account's slate. The address counter is left to expire. */
    public void recordSuccess(String email) {
        try {
            redis.delete(accountKey(email));
        } catch (DataAccessException e) {
            log.warn("Could not reset the sign-in counter: {}", e.getMessage());
        }
    }

    private void rejectIfFull(String key, int limit) {
        String value = redis.opsForValue().get(key);
        if (value == null || parse(value) < limit) {
            return;
        }
        Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
        long retryAfter = ttl == null || ttl <= 0 ? WINDOW.toSeconds() : ttl;
        // One message for both limits: saying which one tripped would tell an attacker whether
        // the account or the address is being watched.
        throw new TooManyRequestsException("TOO_MANY_LOGIN_ATTEMPTS",
                "Too many failed sign-in attempts. Try again in %d minute(s)."
                        .formatted(Math.max(1, (retryAfter + 59) / 60)),
                retryAfter);
    }

    private void increment(String key) {
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            // The window starts at the first failure and is not extended by later ones.
            redis.expire(key, WINDOW);
        }
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Hashed, so Redis holds a counter per account without holding everyone's email address. */
    private static String accountKey(String email) {
        return KEY_PREFIX + "account:" + sha256(email);
    }

    private static String addressKey(String clientAddress) {
        return KEY_PREFIX + "address:" + clientAddress;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", e);
        }
    }
}
