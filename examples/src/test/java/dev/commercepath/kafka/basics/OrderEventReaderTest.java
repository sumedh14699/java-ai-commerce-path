package dev.commercepath.kafka.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.MockConsumer;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The poll loop's bookkeeping, with Kafka's MockConsumer. Real redelivery is in ConsumerGroupsTest. */
class OrderEventReaderTest {

    static final TopicPartition P0 = new TopicPartition("order-events", 0);

    MockConsumer<String, String> consumer = new MockConsumer<>("earliest");
    OrderEventReader reader = new OrderEventReader(consumer);
    List<String> processed = new ArrayList<>();

    @BeforeEach
    void threeEvents() {
        consumer.assign(List.of(P0));
        consumer.updateBeginningOffsets(Map.of(P0, 0L));
        consumer.addRecord(new ConsumerRecord<>("order-events", 0, 0, "ord-1", "PLACED"));
        consumer.addRecord(new ConsumerRecord<>("order-events", 0, 1, "ord-1", "PAID"));
        consumer.addRecord(new ConsumerRecord<>("order-events", 0, 2, "ord-1", "SHIPPED"));
    }

    // region commit-test
    @Test
    void theOffsetIsCommittedAfterEveryRecordIsProcessed() {
        int count = reader.pollOnce(Duration.ofMillis(100), record -> processed.add(record.value()));

        assertThat(count).isEqualTo(3);
        assertThat(processed).containsExactly("PLACED", "PAID", "SHIPPED");
        assertThat(consumer.committed(Set.of(P0)).get(P0).offset()).isEqualTo(3);   // the next record to read
    }

    @Test
    void aFailureCommitsNothingAndMovesBackToTheStartOfTheBatch() {
        assertThatThrownBy(() -> reader.pollOnce(Duration.ofMillis(100), record -> {
            processed.add(record.value());
            if (record.value().equals("PAID")) {
                throw new IllegalStateException("payment service down");
            }
        })).hasMessage("payment service down");

        assertThat(processed).containsExactly("PLACED", "PAID");
        assertThat(consumer.committed(Set.of(P0)).get(P0)).isNull();
        assertThat(consumer.position(P0)).isZero();   // PLACED will be read, and processed, again
    }
    // endregion commit-test
}
