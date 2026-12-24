package dev.commercepath.spring.caching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JitteredTtlTest {

    static final Duration TEN_MINUTES = Duration.ofMinutes(10);

    // region jitter-test
    @Test
    void theLifetimeStaysWithinTheSpread() {
        assertThat(new JitteredTtl(TEN_MINUTES, 0.1, () -> 0.0).getTimeToLive("RUN-9", null))
                .isEqualTo(Duration.ofMinutes(9));
        assertThat(new JitteredTtl(TEN_MINUTES, 0.1, () -> 0.5).getTimeToLive("RUN-9", null))
                .isEqualTo(TEN_MINUTES);
        assertThat(new JitteredTtl(TEN_MINUTES, 0.1, () -> 0.999_999).getTimeToLive("RUN-9", null))
                .isLessThanOrEqualTo(Duration.ofMinutes(11)).isGreaterThan(Duration.ofSeconds(659));
    }

    @Test
    void entriesWrittenTogetherExpireAtDifferentTimes() {
        Random random = new Random(42);   // seeded, so the test always sees the same numbers
        JitteredTtl ttl = new JitteredTtl(TEN_MINUTES, 0.1, random::nextDouble);

        Set<Duration> lifetimes = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            Duration lifetime = ttl.getTimeToLive("SKU-" + i, null);
            assertThat(lifetime).isBetween(Duration.ofMinutes(9), Duration.ofMinutes(11));
            lifetimes.add(lifetime);
        }
        assertThat(lifetimes).hasSizeGreaterThan(900);
    }
    // endregion jitter-test

    @Test
    void aSpreadOfOneOrMoreIsRefused() {
        assertThatThrownBy(() -> new JitteredTtl(TEN_MINUTES, 1.0, () -> 0.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JitteredTtl(Duration.ZERO, 0.1, () -> 0.5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
