package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The listener method on its own. With a broker and the error handler: KafkaErrorHandlingTest. */
class PointsListenerTest {

    List<String> awarded = new ArrayList<>();
    PointsListener listener = new PointsListener((eventId, event) -> awarded.add(eventId + " " + event.orderId()));

    @Test
    void theEventIdComesFromTheHeader() {
        listener.on(new OrderPlaced("ord-1", "c-42", 349_900), "7f0c-event".getBytes(StandardCharsets.UTF_8));

        assertThat(awarded).containsExactly("7f0c-event ord-1");
    }

    @Test
    void anEventThatCanNeverSucceedIsRejectedAsNotRetryable() {
        assertThatThrownBy(() -> listener.on(new OrderPlaced("ord-2", "c-42", -100), new byte[0]))
                .isInstanceOf(InvalidOrderEventException.class);
        assertThat(awarded).isEmpty();
    }
}
