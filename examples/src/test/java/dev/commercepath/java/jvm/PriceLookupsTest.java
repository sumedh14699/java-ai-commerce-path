package dev.commercepath.java.jvm;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PriceLookupsTest {

    private static final Map<String, Long> PRICES = Map.of("RUN-7", 3_999_00L, "RUN-9", 4_499_00L);

    @Test
    void returnsThePriceOrMinusOne() {
        PriceLookups lookups = new PriceLookups(PriceLookups.fromMap(PRICES));

        assertThat(lookups.pricePaise("RUN-7")).isEqualTo(3_999_00L);
        assertThat(lookups.pricePaise("NOPE-1")).isEqualTo(-1L);
    }

    // region record-slow
    @Test
    void aRecordingWithAThresholdKeepsOnlyTheSlowLookup(@TempDir Path dir) throws Exception {
        ToLongFunction<String> source = sku -> {
            if (sku.equals("RUN-9")) {
                pause(Duration.ofMillis(300));   // stands in for a slow call to the price service
            }
            return PRICES.getOrDefault(sku, -1L);
        };
        PriceLookups lookups = new PriceLookups(source);
        Path file = dir.resolve("prices.jfr");

        try (Recording recording = new Recording()) {
            recording.enable("commerce.PriceLookup").withThreshold(Duration.ofMillis(150));
            recording.start();
            for (int i = 0; i < 100; i++) {
                lookups.pricePaise("RUN-7");   // fast: under the threshold, so not stored
            }
            lookups.pricePaise("RUN-9");
            lookups.pricePaise("NOPE-1");
            recording.stop();
            recording.dump(file);
        }

        List<RecordedEvent> events = RecordingFile.readAllEvents(file).stream()
                .filter(e -> e.getEventType().getName().equals("commerce.PriceLookup"))
                .toList();
        assertThat(events).hasSize(1);
        RecordedEvent slow = events.get(0);
        assertThat(slow.getString("sku")).isEqualTo("RUN-9");
        assertThat(slow.getBoolean("found")).isTrue();
        assertThat(slow.getDuration()).isGreaterThanOrEqualTo(Duration.ofMillis(150));
        assertThat(slow.getThread().getJavaName()).isEqualTo(Thread.currentThread().getName());
    }
    // endregion record-slow

    @Test
    void withNoRecordingTheEventIsNeverCommitted() {
        PriceLookups.PriceLookupEvent event = new PriceLookups.PriceLookupEvent();
        event.begin();
        event.end();

        assertThat(event.shouldCommit()).isFalse();
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
