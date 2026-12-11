package io.souqly.listing;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The drain, without a Redis server: what matters here is which commands it sends. The full
 * round trip through Redis and PostgreSQL is covered by {@link ViewCountFlushIT}.
 */
class ViewCounterTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final ViewCounter counter = new ViewCounter(redis);

    @Test
    @DisplayName("the buffer is found with SCAN, never with the blocking KEYS")
    void drainScansInsteadOfKeys() {
        // SCAN may return a key more than once; it must still be drained once.
        Cursor<String> cursor = cursorOver(
                "souqly:views:1", "souqly:views:2", "souqly:views:1");
        when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete("souqly:views:1")).thenReturn("3");
        when(values.getAndDelete("souqly:views:2")).thenReturn("5");

        Map<Long, Long> drained = counter.drain();

        assertThat(drained).containsOnly(Map.entry(1L, 3L), Map.entry(2L, 5L));
        verify(redis, never()).keys(anyString());
        verify(values, times(1)).getAndDelete("souqly:views:1");
        verify(cursor).close();
    }

    @Test
    @DisplayName("a key drained by someone else between the scan and the read is skipped")
    void keyAlreadyDrained() {
        Cursor<String> cursor = cursorOver("souqly:views:7");
        when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete("souqly:views:7")).thenReturn(null);

        assertThat(counter.drain()).isEmpty();
    }

    @Test
    @DisplayName("Redis being down means nothing to flush, not a failed job")
    void redisUnavailable() {
        when(redis.scan(any(ScanOptions.class)))
                .thenThrow(new RedisConnectionFailureException("connection refused"));

        assertThat(counter.drain()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static Cursor<String> cursorOver(String... keys) {
        Cursor<String> cursor = mock(Cursor.class);
        when(cursor.hasNext()).thenReturn(true, appendFalse(keys.length - 1));
        when(cursor.next()).thenReturn(keys[0], java.util.Arrays.copyOfRange(keys, 1, keys.length));
        doCallRealMethod().when(cursor).forEachRemaining(any());
        return cursor;
    }

    /** {@code count} more {@code true}s, then {@code false}. */
    private static Boolean[] appendFalse(int count) {
        Boolean[] answers = new Boolean[count + 1];
        java.util.Arrays.fill(answers, Boolean.TRUE);
        answers[count] = Boolean.FALSE;
        return answers;
    }
}
