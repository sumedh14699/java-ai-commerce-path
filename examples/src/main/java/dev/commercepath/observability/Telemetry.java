package dev.commercepath.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.observation.ObservationHandler.FirstMatchingCompositeObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import io.micrometer.tracing.handler.PropagatingReceiverTracingObservationHandler;
import io.micrometer.tracing.handler.PropagatingSenderTracingObservationHandler;
import io.micrometer.tracing.otel.bridge.EventPublishingContextWrapper;
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext;
import io.micrometer.tracing.otel.bridge.OtelPropagator;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.micrometer.tracing.otel.bridge.Slf4JEventListener;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.ContextStorage;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import java.util.List;

/**
 * Metrics and traces wired by hand, as Spring Boot's auto-configuration would do it: Micrometer's Observation API
 * on top, OpenTelemetry underneath. One observation produces a timer, a span, and trace ids in the log lines.
 */
public final class Telemetry implements AutoCloseable {

    // region log-correlation
    /** Copies the current trace and span ids into the logging MDC as traceId and spanId. */
    private static final Slf4JEventListener LOG_CORRELATION = new Slf4JEventListener();

    static {
        // OpenTelemetry reports each change of the current context; the listener mirrors it into the MDC.
        // This must happen before the first context is used in the JVM.
        ContextStorage.addWrapper(new EventPublishingContextWrapper(LOG_CORRELATION::onEvent));
    }
    // endregion log-correlation

    public final ObservationRegistry observations;
    public final Tracer tracer;
    private final SdkTracerProvider tracerProvider;

    private Telemetry(ObservationRegistry observations, Tracer tracer, SdkTracerProvider tracerProvider) {
        this.observations = observations;
        this.tracer = tracer;
        this.tracerProvider = tracerProvider;
    }

    // region setup
    public static Telemetry create(SpanExporter exporter, MeterRegistry meters) {
        SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
                .setSampler(Sampler.alwaysOn())                          // every trace; Spring Boot's default keeps 10%
                .addSpanProcessor(SimpleSpanProcessor.create(exporter))  // in production, a BatchSpanProcessor
                .build();
        ContextPropagators w3c = ContextPropagators.create(W3CTraceContextPropagator.getInstance());
        OpenTelemetrySdk openTelemetry = OpenTelemetrySdk.builder()
                .setTracerProvider(tracerProvider).setPropagators(w3c).build();
        io.opentelemetry.api.trace.Tracer otelTracer = openTelemetry.getTracer("checkout");
        OtelTracer tracer = new OtelTracer(otelTracer, new OtelCurrentTraceContext(), LOG_CORRELATION::onEvent);
        OtelPropagator propagator = new OtelPropagator(w3c, otelTracer);

        ObservationRegistry observations = ObservationRegistry.create();
        observations.observationConfig()
                .observationHandler(DefaultMeterObservationHandler.builder(meters).build())   // a timer per name
                .observationHandler(new FirstMatchingCompositeObservationHandler(List.of(
                        new PropagatingSenderTracingObservationHandler<>(tracer, propagator),    // adds traceparent
                        new PropagatingReceiverTracingObservationHandler<>(tracer, propagator),  // reads traceparent
                        new DefaultTracingObservationHandler(tracer))));                         // a span
        return new Telemetry(observations, tracer, tracerProvider);
    }
    // endregion setup

    @Override
    public void close() {
        tracerProvider.close();
    }
}
