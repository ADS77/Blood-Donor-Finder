package com.bd.blooddonorfinder.shared.ratelimit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the script on a real Redis. Point TEST_REDIS_PORT at a throwaway one on this machine. */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "\\d+")
class RateLimiterRedisTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final String key = "test:" + UUID.randomUUID();
    private LettuceConnectionFactory connection;
    private StringRedisTemplate redis;
    private RateLimiter limiter;

    @BeforeEach
    void connect() {
        connection = new LettuceConnectionFactory("127.0.0.1", Integer.parseInt(System.getenv("TEST_REDIS_PORT")));
        connection.afterPropertiesSet();
        connection.start();
        redis = new StringRedisTemplate(connection);
        limiter = new RateLimiter(redis);
    }

    @AfterEach
    void disconnect() {
        redis.delete(key);
        connection.destroy();
    }

    @Test
    void limit_isReachedAndLiftedWhenTheWindowEnds() throws InterruptedException {
        Duration shortWindow = Duration.ofMillis(300);
        assertTrue(limiter.tryAcquire(key, 2, shortWindow));
        assertTrue(limiter.tryAcquire(key, 2, shortWindow));
        assertFalse(limiter.tryAcquire(key, 2, shortWindow));

        Thread.sleep(400);

        assertTrue(limiter.tryAcquire(key, 2, shortWindow));
    }

    @Test
    void laterHits_doNotExtendTheWindow() {
        limiter.hit(key, WINDOW);
        redis.expire(key, 10, TimeUnit.SECONDS);

        assertEquals(2, limiter.hit(key, WINDOW));

        assertTrue(redis.getExpire(key) <= 10);
    }

    @Test
    void counterWithoutExpiry_getsOne() {
        redis.opsForValue().set(key, "50");

        assertEquals(51, limiter.hit(key, WINDOW));

        assertTrue(redis.getExpire(key) > 0);
    }
}
