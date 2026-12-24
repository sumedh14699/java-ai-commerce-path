package dev.commercepath.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.transport.ReceiverContext;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class TelemetryTest {

    final InMemorySpanExporter spans = InMemorySpanExporter.create();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final Telemetry telemetry = Telemetry.create(spans, meters);

    @AfterEach
    void stop() {
        telemetry.close();
    }

    @Test
    void oneObservationMakesATimerASpanAndTraceIdsInTheMdc() {
        AtomicReference<String> traceIdInMdc = new AtomicReference<>();

        Observation.createNotStarted("price.lookup", telemetry.observations)
                .lowCardinalityKeyValue("currency", "INR")
                .observe(() -> traceIdInMdc.set(MDC.get("traceId")));

        assertThat(spans.getFinishedSpanItems()).singleElement().satisfies(span -> {
            assertThat(span.getName()).isEqualTo("price.lookup");
            assertThat(traceIdInMdc.get()).isEqualTo(span.getTraceId());
        });
        assertThat(MDC.get("traceId")).isNull();   // cleared when the observation ends

        Timer timer = meters.find("price.lookup").tag("currency", "INR").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
    }

    @Test
    void anIncomingTraceparentIsContinuedNotReplaced() {
        Map<String, String> headers = Map.of("traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01");
        ReceiverContext<Map<String, String>> incoming = new ReceiverContext<>((carrier, key) -> carrier.get(key));
        incoming.setCarrier(headers);

        Observation.createNotStarted("stock.request", () -> incoming, telemetry.observations).observe(() -> {});

        SpanData span = spans.getFinishedSpanItems().getFirst();
        assertThat(span.getTraceId()).isEqualTo("0af7651916cd43dd8448eb211c80319c");   // the caller's trace
        assertThat(span.getParentSpanId()).isEqualTo("b7ad6b7169203331");             // the caller's span
    }
}
