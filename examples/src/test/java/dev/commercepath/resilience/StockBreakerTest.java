package dev.commercepath.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreaker.State;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

class StockBreakerTest {

    MutableClock clock = new MutableClock();
    CircuitBreaker breaker = CircuitBreaker.of("stock", StockBreaker.config(clock));
    AtomicInteger reachedTheService = new AtomicInteger();

    void succeed() {
        breaker.executeSupplier(() -> reachedTheService.incrementAndGet());
    }

    void fail(HttpStatus status) {
        try {
            breaker.executeSupplier(() -> {
                reachedTheService.incrementAndGet();
                throw status.is4xxClientError() ? new HttpClientErrorException(status) : new HttpServerErrorException(status);
            });
        } catch (HttpClientErrorException | HttpServerErrorException expected) {
            // the caller sees the failure; the breaker counts it
        }
    }

    // region breaker-test
    @Test
    void opensAtHalfFailuresFailsFastThenTriesAgainAfterTheWait() {
        for (int i = 0; i < 5; i++) {
            succeed();
            fail(HttpStatus.SERVICE_UNAVAILABLE);
        }
        assertThat(breaker.getState()).isEqualTo(State.OPEN);   // 5 of 10 calls failed

        assertThatThrownBy(this::succeed).isInstanceOf(CallNotPermittedException.class);
        assertThat(reachedTheService).hasValue(10);              // the 11th call never left checkout

        clock.advance(Duration.ofSeconds(30).plusMillis(1));   // just past the 30-second wait
        succeed();
        assertThat(breaker.getState()).isEqualTo(State.HALF_OPEN);
        succeed();
        succeed();
        assertThat(breaker.getState()).isEqualTo(State.CLOSED); // 3 trial calls worked
    }

    @Test
    void aFailingTrialCallOpensItAgain() {
        for (int i = 0; i < 10; i++) {
            fail(HttpStatus.SERVICE_UNAVAILABLE);
        }
        clock.advance(Duration.ofSeconds(30).plusMillis(1));

        succeed();
        fail(HttpStatus.SERVICE_UNAVAILABLE);
        fail(HttpStatus.SERVICE_UNAVAILABLE);

        assertThat(breaker.getState()).isEqualTo(State.OPEN);    // 2 of 3 trials failed: wait another 30 s
    }

    @Test
    void notFoundAnswersDoNotOpenIt() {
        for (int i = 0; i < 20; i++) {
            fail(HttpStatus.NOT_FOUND);
        }
        assertThat(breaker.getState()).isEqualTo(State.CLOSED);
    }
    // endregion breaker-test
}
