package dev.commercepath.dsa.slidingwindow;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Allows at most {@code limit} requests in any rolling window of length {@code window}.
 *
 * <p>This is a <em>sliding window log</em>: it keeps the times of accepted requests,
 * oldest first, and drops times that have fallen out of the window before each decision.
 * Memory per client is at most {@code limit} timestamps.
 *
 * <p>Time is passed in by the caller, in any unit, as long as {@code now} and
 * {@code window} use the same one. Use a monotonic source such as
 * {@code System.nanoTime()}: wall-clock time can jump backwards. Use one instance per
 * client key (user, API key or IP address). Instances are thread safe.
 */
public final class SlidingWindowRateLimiter {

    private final int limit;
    private final long window;
    private final Deque<Long> accepted = new ArrayDeque<>();

    public SlidingWindowRateLimiter(int limit, long window) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1, was " + limit);
        }
        if (window < 1) {
            throw new IllegalArgumentException("window must be at least 1, was " + window);
        }
        this.limit = limit;
        this.window = window;
    }

    // region limiter
    /** Returns true and records the request if it fits in the window ending at {@code now}. */
    public synchronized boolean tryAcquire(long now) {
        // The window is (now - window, now]. Compare by subtraction, never with
        // "time <= now - window": nanoTime() values can overflow and wrap around.
        while (!accepted.isEmpty() && now - accepted.peekFirst() >= window) {
            accepted.pollFirst();
        }
        if (accepted.size() < limit) {
            accepted.addLast(now);
            return true;
        }
        return false;
    }
    // endregion limiter

    /** Decides a whole sequence of request times, in order. Handy for tests and examples. */
    public static boolean[] decideAll(long[] times, int limit, long window) {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(limit, window);
        boolean[] decisions = new boolean[times.length];
        for (int i = 0; i < times.length; i++) {
            decisions[i] = limiter.tryAcquire(times[i]);
        }
        return decisions;
    }
}
