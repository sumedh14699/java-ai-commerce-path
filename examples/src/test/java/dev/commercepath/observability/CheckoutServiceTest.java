package dev.commercepath.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CheckoutServiceTest {

    final InMemorySpanExporter spans = InMemorySpanExporter.create();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final Telemetry telemetry = Telemetry.create(spans, meters);
    final StockStub stockService = new StockStub();
    final ExecutorService confirmations = CheckoutService.confirmationThreads();
    final CapturedLogs logs = new CapturedLogs(CheckoutService.class);
    final CheckoutService checkout = new CheckoutService(telemetry.observations,
            CheckoutService.stockClient(stockService.url(), telemetry.observations), confirmations);

    @AfterEach
    void stop() {
        logs.close();
        confirmations.shutdownNow();
        stockService.close();
        telemetry.close();
    }

    // region trace-test
    @Test
    void oneCheckoutIsOneTraceAcrossTheHttpCallTheLogsAndTheConfirmationThread() throws Exception {
        checkout.checkout("ord-1", "upi").get(5, TimeUnit.SECONDS);

        SpanData root = spans.getFinishedSpanItems().stream().filter(s -> s.getName().equals("checkout")).findFirst().orElseThrow();
        String traceId = root.getTraceId();
        assertThat(spans.getFinishedSpanItems()).extracting(SpanData::getTraceId).containsOnly(traceId);
        assertThat(spans.getFinishedSpanItems()).extracting(SpanData::getName).contains("checkout", "http get");

        assertThat(stockService.traceparents).singleElement().asString()
                .startsWith("00-" + traceId + "-");                             // the stock service can join the trace
        assertThat(logs.lines).extracting(CapturedLogs.Line::traceId).containsOnly(traceId);
        assertThat(logs.lines).extracting(CapturedLogs.Line::message)
                .containsExactly("order ord-1 checked out, 7 units left", "confirmation sent for order ord-1");
    }
    // endregion trace-test

    // region tags-test
    @Test
    void theOrderIdIsOnTheSpanButNotOnTheMetric() throws Exception {
        checkout.checkout("ord-1", "upi").get(5, TimeUnit.SECONDS);
        checkout.checkout("ord-2", "upi").get(5, TimeUnit.SECONDS);

        List<SpanData> checkoutSpans = spans.getFinishedSpanItems().stream().filter(s -> s.getName().equals("checkout")).toList();
        assertThat(checkoutSpans).extracting(s -> s.getAttributes().get(AttributeKey.stringKey("order.id")))
                .containsExactlyInAnyOrder("ord-1", "ord-2");

        assertThat(meters.find("checkout").timers()).singleElement().satisfies(timer -> {
            assertThat(timer.count()).isEqualTo(2);                               // one timer for both orders
            assertThat(timer.getId().getTags()).contains(Tag.of("payment.method", "upi"))
                    .extracting(Tag::getKey).doesNotContain("order.id");
        });
    }
    // endregion tags-test
}
