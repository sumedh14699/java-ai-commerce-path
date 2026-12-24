package dev.commercepath.design.cases;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;

/** A rate limit for one client inside one process: bursts up to capacity, refilled at a steady rate. */
public final class TokenBucket {

    private final double capacity;
    private final double perSecond;
    private final InstantSource clock;
    private double tokens;
    private Instant updatedAt;

    public TokenBucket(int capacity, double perSecond, InstantSource clock) {
        this.capacity = capacity;
        this.perSecond = perSecond;
        this.clock = clock;
        this.tokens = capacity;
        this.updatedAt = clock.instant();
    }

    // region acquire
    /** Takes one token if there is one. A full bucket allows a burst of capacity requests at once. */
    public synchronized boolean tryAcquire() {
        refill();
        if (tokens < 1) {
            return false;
        }
        tokens -= 1;
        return true;
    }

    /** How long until the next token: what a Retry-After header should say. Zero if one is free now. */
    public synchronized Duration retryAfter() {
        refill();
        return tokens >= 1 ? Duration.ZERO : Duration.ofNanos((long) Math.ceil((1 - tokens) / perSecond * 1e9));
    }

    private void refill() {
        Instant now = clock.instant();
        double seconds = Duration.between(updatedAt, now).toNanos() / 1e9;
        tokens = Math.min(capacity, tokens + seconds * perSecond);   // an idle client cannot save up more than capacity
        updatedAt = now;
    }
    // endregion acquire
}
