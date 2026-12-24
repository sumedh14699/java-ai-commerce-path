package dev.commercepath.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

class StockClientTest {

    static StockClient client(FakeServer server) {
        return new StockClient(StockClient.restClient(server.url(), Duration.ofSeconds(1), Duration.ofMillis(300)));
    }

    @BeforeAll
    static void warmUp() {   // the first call in a JVM pays for class loading; keep it out of the timings
        try (FakeServer server = new FakeServer(exchange -> FakeServer.reply(exchange, 200, "1"))) {
            client(server).available("RUN-9");
        }
    }

    static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    @Test
    void readsTheStockLevel() {
        try (FakeServer server = new FakeServer(exchange -> FakeServer.reply(exchange, 200, "7"))) {
            assertThat(client(server).available("RUN-9")).isEqualTo(7);
        }
    }

    // region timeout-test
    @Test
    void aServiceThatDoesNotAnswerFailsAfterTheReadTimeout() {
        try (FakeServer silent = new FakeServer(exchange -> {
            FakeServer.pause(3_000);
            FakeServer.reply(exchange, 200, "7");
        })) {
            long start = System.nanoTime();

            assertThatThrownBy(() -> client(silent).available("RUN-9"))
                    .isInstanceOf(ResourceAccessException.class)
                    .hasRootCauseInstanceOf(HttpTimeoutException.class);
            assertThat(millisSince(start)).isLessThan(2_000);   // about 300 ms, not 3 s
        }
    }

    @Test
    void theTimeoutAlsoCoversASlowBodyButReportsItAsAParseError() {
        try (FakeServer dripping = new FakeServer(exchange -> {
            byte[] body = "12345".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);   // headers at once
            try (OutputStream out = exchange.getResponseBody()) {
                for (byte b : body) {                          // then one byte every 600 ms
                    out.write(b);
                    out.flush();
                    FakeServer.pause(600);
                }
            }
        })) {
            long start = System.nanoTime();

            assertThatThrownBy(() -> client(dripping).available("RUN-9"))
                    .isInstanceOf(RestClientException.class)
                    .isNotInstanceOf(ResourceAccessException.class)
                    .hasCauseInstanceOf(HttpMessageNotReadableException.class)
                    .hasMessageContaining("Error while extracting response");
            assertThat(millisSince(start)).isLessThan(2_000);   // about 300 ms, not 3 s
        }
    }
    // endregion timeout-test
}
