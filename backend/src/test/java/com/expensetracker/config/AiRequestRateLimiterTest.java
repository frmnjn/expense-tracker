package com.expensetracker.config;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiRequestRateLimiterTest {

    @Test
    void allowsUpToMaxThenBlocksUntilWindowResets() {
        AtomicLong now = new AtomicLong(1_000);
        AiRequestRateLimiter limiter = new AiRequestRateLimiter(true, 3, 60_000, now::get);

        assertEquals(0, limiter.tryAcquire("ip1"));
        assertEquals(0, limiter.tryAcquire("ip1"));
        assertEquals(0, limiter.tryAcquire("ip1"));
        long retryAfter = limiter.tryAcquire("ip1");
        assertTrue(retryAfter > 0);
        assertEquals(0, limiter.tryAcquire("ip2"));

        now.addAndGet(60_000);
        assertEquals(0, limiter.tryAcquire("ip1"));
    }

    @Test
    void disabledLimiterAlwaysAllows() {
        AiRequestRateLimiter limiter = new AiRequestRateLimiter(false, 1, 60_000, () -> 1_000L);

        assertEquals(0, limiter.tryAcquire("ip1"));
        assertEquals(0, limiter.tryAcquire("ip1"));
    }
}
