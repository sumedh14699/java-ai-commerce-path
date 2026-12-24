package dev.commercepath.kafka.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import dev.commercepath.kafka.TestKafka;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;

/** The publisher's own logic, with Kafka's MockProducer. Partitions and ordering on a real broker: PartitionsTest. */
class OrderEventPublisherTest {

    @Test
    void theOrderIdIsTheKey() throws Exception {
        MockProducer<String, String> producer = new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
        try (OrderEventPublisher publisher = new OrderEventPublisher(producer, "order-events")) {
            publisher.publish("ord-1", "PLACED");
            publisher.publish("ord-1", "PAID");
        }

        assertThat(producer.history()).extracting(ProducerRecord::topic, ProducerRecord::key, ProducerRecord::value)
                .containsExactly(
                        tuple("order-events", "ord-1", "PLACED"),
                        tuple("order-events", "ord-1", "PAID"));
    }

    // region failure-test
    @Test
    void aFailedSendReachesTheCaller() {
        MockProducer<String, String> producer = new MockProducer<>(false, null, new StringSerializer(), new StringSerializer());
        OrderEventPublisher publisher = new OrderEventPublisher(producer, "order-events");

        CompletableFuture<Void> call = CompletableFuture.runAsync(() -> {
            try {
                publisher.publish("ord-1", "PLACED");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        TestKafka.until(Duration.ofSeconds(5), Thread::onSpinWait, () -> producer.history().size() == 1);
        producer.errorNext(new TimeoutException("Expiring 1 record(s): 120000 ms has passed since batch creation"));

        assertThatThrownBy(call::join).rootCause()
                .isInstanceOf(TimeoutException.class)
                .hasMessageContaining("120000 ms");
    }
    // endregion failure-test

    @Test
    void everySettingIsWrittenDown() {
        assertThat(OrderEventPublisher.config("localhost:9092"))
                .containsEntry(ProducerConfig.ACKS_CONFIG, "all")
                .containsEntry(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true)
                .containsEntry(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 120_000);
    }

}
