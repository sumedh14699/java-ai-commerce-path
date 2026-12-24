package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import org.junit.jupiter.api.Test;

class RateLimiterPitfallsTest {

    // region per-instance
    @Test
    void aLimitKeptInEachInstanceLetsAClientThroughOncePerInstance() {
        InstantSource frozen = InstantSource.fixed(Instant.parse("2026-12-24T10:00:00Z"));
        List<TokenBucket> instances = List.of(          // three copies of the service, each with "10 requests"
                new TokenBucket(10, 1, frozen), new TokenBucket(10, 1, frozen), new TokenBucket(10, 1, frozen));

        int allowed = 0;
        for (int request = 0; request < 60; request++) {
            if (instances.get(request % 3).tryAcquire()) {   // the load balancer spreads one client's requests
                allowed++;
            }
        }
        assertThat(allowed).isEqualTo(30);                   // the client asked for a limit of 10 and got 30
    }
    // endregion per-instance
}
