package io.souqly.auth;

import io.souqly.shared.error.TooManyRequestsException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The counting rules, against a stubbed Redis. The end-to-end lockout is in AuthControllerIT. */
class LoginThrottleTest {

    private static final String EMAIL = "ahmed@example.com";
    private static final String ADDRESS = "203.0.113.7";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final LoginThrottle throttle = new LoginThrottle(redis);

    LoginThrottleTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    @DisplayName("under both limits, the attempt goes ahead")
    void underTheLimit() {
        when(values.get(anyString())).thenReturn(
                String.valueOf(LoginThrottle.MAX_FAILURES_PER_ACCOUNT - 1));

        assertThatCode(() -> throttle.check(EMAIL, ADDRESS)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a full account counter refuses the attempt and says when to come back")
    void accountLimitReached() {
        when(values.get(argThat((String key) -> key.contains(":account:"))))
                .thenReturn(String.valueOf(LoginThrottle.MAX_FAILURES_PER_ACCOUNT));
        when(redis.getExpire(anyString(), eq(TimeUnit.SECONDS))).thenReturn(420L);

        assertThatThrownBy(() -> throttle.check(EMAIL, ADDRESS))
                .isInstanceOfSatisfying(TooManyRequestsException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("TOO_MANY_LOGIN_ATTEMPTS");
                    assertThat(e.getRetryAfterSeconds()).isEqualTo(420L);
                    assertThat(e.getMessage()).contains("7 minute");
                });
    }

    @Test
    @DisplayName("a full address counter refuses the attempt even for a fresh account")
    void addressLimitReached() {
        when(values.get(argThat((String key) -> key.contains(":address:"))))
                .thenReturn(String.valueOf(LoginThrottle.MAX_FAILURES_PER_ADDRESS));
        when(redis.getExpire(anyString(), eq(TimeUnit.SECONDS))).thenReturn(60L);

        assertThatThrownBy(() -> throttle.check("someone-else@example.com", ADDRESS))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    @DisplayName("the first failure starts the window; later ones do not extend it")
    void windowStartsAtFirstFailure() {
        when(values.increment(anyString())).thenReturn(1L);
        throttle.recordFailure(EMAIL, ADDRESS);
        verify(redis, org.mockito.Mockito.times(2)).expire(anyString(), eq(LoginThrottle.WINDOW));

        org.mockito.Mockito.clearInvocations(redis);
        when(values.increment(anyString())).thenReturn(4L);
        throttle.recordFailure(EMAIL, ADDRESS);
        verify(redis, never()).expire(anyString(), eq(LoginThrottle.WINDOW));
    }

    @Test
    @DisplayName("the account key is a hash, so Redis never holds the email address")
    void emailIsNotStoredInTheKey() {
        when(values.increment(anyString())).thenReturn(2L);

        throttle.recordFailure(EMAIL, ADDRESS);

        verify(values).increment(argThat((String key) ->
                key.startsWith(LoginThrottle.KEY_PREFIX + "account:") && !key.contains("ahmed")));
    }

    @Test
    @DisplayName("Redis being down lets people sign in rather than locking everyone out")
    void failsOpen() {
        when(values.get(anyString()))
                .thenThrow(new RedisConnectionFailureException("connection refused"));
        when(values.increment(anyString()))
                .thenThrow(new RedisConnectionFailureException("connection refused"));

        assertThatCode(() -> throttle.check(EMAIL, ADDRESS)).doesNotThrowAnyException();
        assertThatCode(() -> throttle.recordFailure(EMAIL, ADDRESS)).doesNotThrowAnyException();
    }
}
