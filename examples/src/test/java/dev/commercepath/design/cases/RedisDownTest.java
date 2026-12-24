package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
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

    // region hung-redis
    @Test
    void aRedisThatNeverAnswersNeedsAShortTimeoutOrFailingOpenStillStalls() throws Exception {
        assertThat(LettuceClientConfiguration.defaultConfiguration().getCommandTimeout())
                .isEqualTo(Duration.ofSeconds(60));                        // the default: a minute per request

        try (ServerSocket silent = new ServerSocket(0)) {                  // accepts connections, never answers
            List<Socket> held = new CopyOnWriteArrayList<>();
            Thread.ofVirtual().start(() -> acceptForever(silent, held));
            LettuceConnectionFactory hung = CasesRedis.at(silent.getLocalPort(), Duration.ofMillis(200));
            try {
                RedisTokenBucket limiter = new RedisTokenBucket(new StringRedisTemplate(hung), 10, 1, true);
                long start = System.nanoTime();

                assertThat(limiter.tryAcquire("customer-1").allowed()).isTrue();   // failed open...
                assertThat(Duration.ofNanos(System.nanoTime() - start))
                        .isLessThan(Duration.ofSeconds(5));                         // ...in well under a minute
            } finally {
                hung.destroy();
            }
        }
    }
    // endregion hung-redis

    private static void acceptForever(ServerSocket server, List<Socket> held) {
        try {
            while (true) {
                held.add(server.accept());                                 // kept open, never read or written
            }
        } catch (IOException closed) {
            // the test is over
        }
    }
}
