package com.expensetracker.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Pembatas request pemicu AI per klien (in-memory, fixed window) agar kuota
 * Gemini/DeepSeek tidak habis karena loop atau spam.
 */
@Component
public class AiRequestRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private static final class Window {
        long start;
        int count;

        Window(long start) {
            this.start = start;
            this.count = 1;
        }
    }

    private final boolean enabled;
    private final int maxRequests;
    private final long windowMillis;
    private final LongSupplier clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Autowired
    public AiRequestRateLimiter(@Value("${ai.rate-limit.enabled:true}") boolean enabled,
                                @Value("${ai.rate-limit.max:10}") int maxRequests,
                                @Value("${ai.rate-limit.window-seconds:60}") long windowSeconds) {
        this(enabled, maxRequests, windowSeconds * 1000L, System::currentTimeMillis);
    }

    AiRequestRateLimiter(boolean enabled, int maxRequests, long windowMillis, LongSupplier clock) {
        this.enabled = enabled;
        this.maxRequests = maxRequests;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    /**
     * Mengembalikan 0 bila request diizinkan, atau jumlah detik untuk Retry-After
     * bila klien sudah melewati batas pada window berjalan.
     */
    public synchronized long tryAcquire(String key) {
        if (!enabled || maxRequests <= 0) {
            return 0;
        }
        long now = clock.getAsLong();
        prune(now);
        Window window = windows.get(key);
        if (window == null || now - window.start >= windowMillis) {
            windows.put(key, new Window(now));
            return 0;
        }
        if (window.count >= maxRequests) {
            long remaining = window.start + windowMillis - now;
            return Math.max(1, (remaining + 999) / 1000);
        }
        window.count++;
        return 0;
    }

    private void prune(long now) {
        if (windows.size() <= MAX_TRACKED_KEYS) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().start >= windowMillis);
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.clear();
        }
    }
}
