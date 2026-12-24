package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TokenBucketTest {

    final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-24T10:00:00Z"));
    final InstantSource clock = now::get;

    void advance(Duration duration) {
        now.updateAndGet(t -> t.plus(duration));
    }

    // region bucket-test
    @Test
    void allowsABurstThenOneRequestPerToken() {
        TokenBucket bucket = new TokenBucket(5, 1, clock);   // bursts of 5, then 1 a second

        for (int i = 0; i < 5; i++) {
            assertThat(bucket.tryAcquire()).isTrue();
        }
        assertThat(bucket.tryAcquire()).isFalse();
        assertThat(bucket.retryAfter()).isEqualTo(Duration.ofSeconds(1));

        advance(Duration.ofSeconds(2));
        assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isFalse();
    }

    @Test
    void aQuietClientCannotSaveUpMoreThanTheCapacity() {
        TokenBucket bucket = new TokenBucket(5, 1, clock);

        advance(Duration.ofHours(1));

        int allowed = 0;
        while (bucket.tryAcquire()) {
            allowed++;
        }
        assertThat(allowed).isEqualTo(5);
    }
    // endregion bucket-test
}
