package dev.commercepath.cloud.gcp;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;

class CloudGcpPitfallsTest {

    // region last-write-test
    @Test
    void withoutAVersionALateOldEventUndoesANewOne() {
        Map<String, Integer> lastWriteWins = new HashMap<>();
        // Pub/Sub does not keep order: version 2 arrives before 1.
        lastWriteWins.put("TR-2", 0);   // version 2: sold out
        lastWriteWins.put("TR-2", 4);   // version 1, late: 4 left
        assertThat(lastWriteWins.get("TR-2")).isEqualTo(4); // wrong

        InMemoryStockIndex index = new InMemoryStockIndex();
        index.apply(new StockChanged("TR-2", 0, 2));
        index.apply(new StockChanged("TR-2", 4, 1));
        assertThat(index.level("TR-2").orElseThrow().available()).isZero();
    }
    // endregion last-write-test

    // region grace-test
    @Test
    void aRequestLongerThanTheGracePeriodIsCutOff() throws Exception {
        var slow = new StockEventsAppTest.SlowEndpoint();
        ConfigurableApplicationContext ctx = StockEventsAppTest
                .withSlowEndpoint(slow)
                .run("--PORT=0",
                        "--spring.lifecycle.timeout-per-shutdown-phase=1s");
        try (HttpClient http = HttpClient.newHttpClient()) {
            CompletableFuture<HttpResponse<String>> inFlight = http.sendAsync(
                    HttpRequest.newBuilder(Push.uri(
                            StockEventsAppTest.port(ctx), "/slow")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(slow.entered.await(10, SECONDS)).isTrue();

            long start = System.nanoTime();
            ctx.close();   // gives up on the request after 1 second
            assertThat(System.nanoTime() - start).isLessThan(SECONDS.toNanos(5));
            assertThatThrownBy(() -> inFlight.get(10, SECONDS))
                    .isInstanceOf(ExecutionException.class);
        } finally {
            slow.release.countDown();
            ctx.close();
        }
    }
    // endregion grace-test
}
