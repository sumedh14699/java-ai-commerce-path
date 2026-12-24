package dev.commercepath.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

class StockRetriesTest {

    RetryTemplate retry = new RetryTemplate(StockRetries.policy());

    @BeforeAll
    static void warmUp() {
        FakeServer.warmUp();
    }

    static StockClient client(FakeServer server) {
        return new StockClient(StockClient.restClient(server.url(), Duration.ofMillis(200), Duration.ofMillis(300)));
    }

    // region retry-test
    @Test
    void aServiceThatIsBrieflyUnavailableIsTriedAgain() {
        AtomicInteger attempt = new AtomicInteger();
        try (FakeServer server = new FakeServer(exchange ->
                FakeServer.reply(exchange, attempt.incrementAndGet() <= 2 ? 503 : 200, "7"))) {

            assertThat(retry.invoke(() -> client(server).available("RUN-9"))).isEqualTo(7);
            assertThat(server.calls).hasValue(3);
        }
    }

    @Test
    void aBadRequestIsNotTriedAgain() {
        try (FakeServer server = new FakeServer(exchange -> FakeServer.reply(exchange, 400, "{}"))) {

            assertThatThrownBy(() -> retry.invoke(() -> client(server).available("RUN 9")))
                    .isInstanceOf(HttpClientErrorException.BadRequest.class);
            assertThat(server.calls).hasValue(1);   // the same request would fail the same way
        }
    }

    @Test
    void aTimeoutWhileReadingTheBodyIsNotRecognisedAsATimeout() {
        try (FakeServer dripping = new FakeServer(exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, 5);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write('1');
                out.flush();
                FakeServer.pause(1_000);   // the rest of the body never arrives in time
                out.write("2345".getBytes(StandardCharsets.UTF_8));
            }
        })) {
            assertThatThrownBy(() -> retry.invoke(() -> client(dripping).available("RUN-9")))
                    .isInstanceOf(RestClientException.class)
                    .isNotInstanceOf(ResourceAccessException.class);
            assertThat(dripping.calls).hasValue(1);   // a parse error, so the policy does not retry it
        }
    }
    // endregion retry-test

    // region idempotency-test
    /** The stock service reserves, then answers too late; the retry carries the same key. */
    @Test
    void aRetriedReservationWithTheSameKeyReservesOnce() {
        Set<String> keysSeen = ConcurrentHashMap.newKeySet();
        AtomicInteger reservations = new AtomicInteger();
        try (FakeServer server = new FakeServer(exchange -> {
            String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            if (keysSeen.add(key) && reservations.incrementAndGet() == 1) {
                FakeServer.pause(1_000);   // done, but the answer arrives after the client gave up
            }
            FakeServer.reply(exchange, 201, "");
        })) {
            String key = UUID.randomUUID().toString();   // made once, before the first attempt

            retry.invoke(() -> client(server).reserve("RUN-9", 1, key));

            assertThat(server.calls).hasValue(2);
            assertThat(reservations).hasValue(1);
        }
    }
    // endregion idempotency-test
}
