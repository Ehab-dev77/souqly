package io.souqly.listing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Counts views in Redis and flushes them to PostgreSQL in batches.
 *
 * <p>Incrementing {@code listings.view_count} on every page view makes a popular advert a single
 * hot row: every viewer takes a row lock, and the writes queue behind each other on the one
 * advert that most needs to be fast. Worse, each increment is a write to a table that is
 * otherwise almost read-only, which churns the index and inflates WAL.
 *
 * <p>So a view is one {@code INCR} in Redis, and a scheduled job moves the totals across every
 * minute. The cost is that a count can be up to a minute stale and that views buffered when
 * Redis dies are lost — for a view counter that is the right trade, and it is recorded in the
 * README rather than hidden.
 */
@Component
public class ViewCounter {

    private static final Logger log = LoggerFactory.getLogger(ViewCounter.class);

    static final String KEY_PREFIX = "souqly:views:";

    /** If the flush job stops, the buffer still expires instead of growing without bound. */
    private static final Duration BUFFER_TTL = Duration.ofHours(6);

    /** A hint to Redis for how many keys to examine per SCAN step. */
    private static final long SCAN_BATCH = 500;

    private final StringRedisTemplate redis;

    public ViewCounter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Records one view.
     *
     * <p>Never throws: a browse page must still render when the counter is unavailable. A lost
     * view is not worth a 500.
     */
    public void recordView(Long listingId) {
        String key = KEY_PREFIX + listingId;
        try {
            Long total = redis.opsForValue().increment(key);
            if (total != null && total == 1L) {
                redis.expire(key, BUFFER_TTL);
            }
        } catch (DataAccessException e) {
            log.debug("Could not buffer a view for listing {}: {}", listingId, e.getMessage());
        }
    }

    /**
     * Takes everything buffered so far and clears it.
     *
     * <p>{@code GETDEL} is what makes this safe to run while views keep arriving: reading and
     * clearing in one command means a view counted between a read and a separate delete cannot
     * be thrown away.
     *
     * @return listing id to the number of views to add
     */
    public Map<Long, Long> drain() {
        Map<Long, Long> drained = new HashMap<>();
        try {
            for (String key : bufferKeys()) {
                String value = redis.opsForValue().getAndDelete(key);
                if (value == null) {
                    continue;
                }
                try {
                    long views = Long.parseLong(value);
                    if (views > 0) {
                        drained.put(Long.valueOf(key.substring(KEY_PREFIX.length())), views);
                    }
                } catch (NumberFormatException e) {
                    log.warn("Discarding malformed view buffer at {}", key);
                }
            }
        } catch (DataAccessException e) {
            log.warn("Could not drain view buffers: {}", e.getMessage());
        }
        return drained;
    }

    /**
     * Every buffer key, found with {@code SCAN} rather than {@code KEYS}.
     *
     * <p>{@code KEYS} walks the whole keyspace in one go, and Redis serves nothing else until it
     * finishes — every view being recorded waits behind the job meant to make views cheap.
     * {@code SCAN} returns the same keys a batch at a time. It may report a key twice, so the
     * keys are collected into a set; a key created mid-scan may be missed, and is simply picked up
     * by the next flush.
     */
    private Set<String> bufferKeys() {
        Set<String> keys = new HashSet<>();
        ScanOptions options = ScanOptions.scanOptions()
                .match(KEY_PREFIX + "*")
                .count(SCAN_BATCH)
                .build();
        try (Cursor<String> cursor = redis.scan(options)) {
            cursor.forEachRemaining(keys::add);
        }
        return keys;
    }
}
