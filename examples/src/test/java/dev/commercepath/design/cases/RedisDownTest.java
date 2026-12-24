package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** These need no Redis: "down" is a port where nothing listens. */
class RedisDownTest {

    final LettuceConnectionFactory down = CasesRedis.down();
    final StringRedisTemplate redis = new StringRedisTemplate(down);

    @AfterEach
    void close() {
        down.destroy();
    }

    // region redis-down-test
    @Test
    void whenRedisIsDownTheLimiterDoesWhatItWasToldTo() {
        RedisTokenBucket failOpen = new RedisTokenBucket(redis, 10, 1, true);     // product search: keep selling
        RedisTokenBucket failClosed = new RedisTokenBucket(redis, 10, 1, false);  // one-time passwords: refuse

        assertThat(failOpen.tryAcquire("customer-1").allowed()).isTrue();
        assertThat(failClosed.tryAcquire("customer-1").allowed()).isFalse();
    }

    @Test
    void aRefusalIs429WithWholeSecondsToWait() {
        ResponseEntity<Void> refusal = new RedisTokenBucket.Decision(false, Duration.ofMillis(1_200)).refusal();

        assertThat(refusal.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(refusal.getHeaders().getFirst("Retry-After")).isEqualTo("2");   // rounded up, never 0
    }
    // endregion redis-down-test
}
