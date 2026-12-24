package dev.commercepath.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Each test is a small slip, and what it costs when someone is trying to find a problem. */
class ObservabilityPitfallsTest {

    final InMemorySpanExporter spans = InMemorySpanExporter.create();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final Telemetry telemetry = Telemetry.create(spans, meters);
    final StockStub stockService = new StockStub();
    final CapturedLogs logs = new CapturedLogs(CheckoutService.class);

    @AfterEach
    void stop() {
        logs.close();
        stockService.close();
        telemetry.close();
    }

    // region cardinality
    @Test
    void anOrderIdAsAMetricTagMakesOneTimerPerOrder() {
        for (int i = 1; i <= 1_000; i++) {
            Observation.createNotStarted("checkout", telemetry.observations)
                    .lowCardinalityKeyValue("order.id", "ord-" + i)   // should have been highCardinalityKeyValue
                    .observe(() -> {});
        }
        assertThat(meters.find("checkout").timers()).hasSize(1_000);   // and a million after a busy month
    }
    // endregion cardinality

    // region lost-context
    @Test
    void aPlainExecutorLosesTheTraceIdInTheLogs() throws Exception {
        ExecutorService plain = Executors.newFixedThreadPool(2);
        try {
            new CheckoutService(telemetry.observations,
                    CheckoutService.stockClient(stockService.url(), telemetry.observations), plain)
                    .checkout("ord-1", "upi").get(5, TimeUnit.SECONDS);
        } finally {
            plain.shutdownNow();
        }

        assertThat(logs.lines).hasSize(2);
        assertThat(logs.lines.get(0).traceId()).isNotNull();   // "order ord-1 checked out": in the trace
        assertThat(logs.lines.get(1).traceId()).isNull();      // "confirmation sent": cannot be found by trace id
    }

    @Test
    void aClientBuiltWithoutTheRegistrySendsNoTraceparent() throws Exception {
        ExecutorService threads = CheckoutService.confirmationThreads();
        try {
            new CheckoutService(telemetry.observations, RestClient.create(stockService.url()), threads)
                    .checkout("ord-1", "upi").get(5, TimeUnit.SECONDS);
        } finally {
            threads.shutdownNow();
        }

        assertThat(stockService.traceparents).containsExactly("none");   // the stock service starts a new trace
        assertThat(spans.getFinishedSpanItems()).extracting(SpanData::getName).containsExactly("checkout");   // no span for the call
    }
    // endregion lost-context
}
