package com.bd.blooddonorfinder.shared.ratelimit;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Counts events per key in a fixed time window, shared by all instances.
 *
 * <p>Counting and setting the expiry happen in one step. As two commands, a
 * failure in between left a counter that never expired, which locked its
 * owner out for good. A counter found without an expiry is given one.</p>
 *
 * <p>Redis failures are passed on: each caller decides whether to let the
 * request through.</p>
 */
@Component
@RequiredArgsConstructor
public class RateLimiter {

    static final String HIT_SCRIPT = """
            local count = redis.call('INCR', KEYS[1])
            if redis.call('PTTL', KEYS[1]) < 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """;
    private static final RedisScript<Long> HIT = new DefaultRedisScript<>(HIT_SCRIPT, Long.class);

    private final StringRedisTemplate redisTemplate;

    /** Counts one event; false once the window holds more than {@code limit}. */
    public boolean tryAcquire(String key, int limit, Duration window) {
        return hit(key, window) <= limit;
    }

    /** Counts one event and returns how many the current window holds. */
    public long hit(String key, Duration window) {
        Long count = redisTemplate.execute(HIT, List.of(key), String.valueOf(window.toMillis()));
        return count == null ? 0L : count;
    }
}
