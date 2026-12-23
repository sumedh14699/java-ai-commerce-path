package dev.commercepath.dsa.slidingwindow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/sliding-window.test.ts. */
class SlidingWindowRateLimiterTest {

    @Test
    void allowsUpToTheLimitThenRejects() {
        long[] times = {1, 2, 3, 3, 5, 8, 9, 9, 10};
        boolean[] decisions = SlidingWindowRateLimiter.decideAll(times, 3, 5);
        assertThat(decisions).containsExactly(true, true, true, false, false, true, true, true, false);
    }

    @Test
    void handlesNoRequests() {
        assertThat(SlidingWindowRateLimiter.decideAll(new long[] {}, 3, 5)).isEmpty();
    }

    @Test
    void handlesOneRequest() {
        assertThat(SlidingWindowRateLimiter.decideAll(new long[] {42}, 1, 5)).containsExactly(true);
    }

    @Test
    void treatsTheWindowAsOpenAtTheStart() {
        // The window ending at 5 is (0, 5], so a request at 0 no longer counts.
        assertThat(SlidingWindowRateLimiter.decideAll(new long[] {0, 5}, 1, 5)).containsExactly(true, true);
        assertThat(SlidingWindowRateLimiter.decideAll(new long[] {0, 4}, 1, 5)).containsExactly(true, false);
    }

    @Test
    void survivesTheClockWrappingAround() {
        // System.nanoTime() can overflow. 18 units pass between these two calls.
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(1, 10);
        assertThat(limiter.tryAcquire(Long.MAX_VALUE - 2)).isTrue();
        assertThat(limiter.tryAcquire(Long.MAX_VALUE + 5)).isFalse(); // 7 units later: still inside
        assertThat(limiter.tryAcquire(Long.MIN_VALUE + 15)).isTrue();
    }

    @Test
    void handlesManyRequestsAtTheSameInstant() {
        assertThat(SlidingWindowRateLimiter.decideAll(new long[] {7, 7, 7, 7}, 2, 10))
                .containsExactly(true, true, false, false);
    }

    @Test
    void agreesWithABruteForceCountOverALongStream() {
        Random random = new Random(3);
        long[] times = new long[100_000];
        long now = 0;
        for (int i = 0; i < times.length; i++) {
            now += random.nextInt(3);
            times[i] = now;
        }
        boolean[] fast = SlidingWindowRateLimiter.decideAll(times, 5, 20);

        List<Long> accepted = new ArrayList<>();
        for (int i = 0; i < times.length; i++) {
            long t = times[i];
            long inWindow = accepted.stream().filter(a -> a > t - 20).count();
            boolean allow = inWindow < 5;
            if (allow) {
                accepted.add(t);
            }
            assertThat(fast[i]).as("request %d at %d", i, t).isEqualTo(allow);
            if (accepted.size() > 50) {
                accepted.subList(0, accepted.size() - 10).clear(); // keep the brute force fast
            }
        }
    }

    @Test
    void isSafeUnderConcurrentCalls() throws Exception {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(100, 1_000);
        List<Future<Boolean>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 1_000; i++) {
                results.add(executor.submit(() -> limiter.tryAcquire(500)));
            }
        }
        long allowed = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                allowed++;
            }
        }
        assertThat(allowed).isEqualTo(100);
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new SlidingWindowRateLimiter(0, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SlidingWindowRateLimiter(1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
