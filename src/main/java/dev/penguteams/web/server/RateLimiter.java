package dev.penguteams.web.server;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/** Sliding-window limiter: at most {@code maxEvents} per key within {@code windowMillis}. */
public final class RateLimiter {
    private final int maxEvents;
    private final long windowMillis;
    private final LongSupplier clock;
    private final Map<String, Deque<Long>> events = new ConcurrentHashMap<>();

    public RateLimiter(int maxEvents, long windowMillis, LongSupplier clock) {
        this.maxEvents = maxEvents;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    public RateLimiter(int maxEvents, long windowMillis) {
        this(maxEvents, windowMillis, System::currentTimeMillis);
    }

    /** Records an attempt and returns false when the key is over its limit (the attempt is still recorded). */
    public boolean tryAcquire(String key) {
        long now = clock.getAsLong();
        Deque<Long> q = events.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= windowMillis) {
                q.pollFirst();
            }
            boolean allowed = q.size() < maxEvents;
            if (q.size() < maxEvents * 2) {
                q.addLast(now);
            }
            return allowed;
        }
    }

    /** Forgets keys whose window has passed. */
    public void prune() {
        long now = clock.getAsLong();
        events.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                Long last = e.getValue().peekLast();
                return last == null || now - last >= windowMillis;
            }
        });
    }
}
