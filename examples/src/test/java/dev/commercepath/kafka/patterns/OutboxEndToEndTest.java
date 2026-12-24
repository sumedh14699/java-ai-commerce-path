package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.kafka.TestKafka;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Order service, outbox, relay, broker, listener and ledger together, with the relay crashing once. */
@Testcontainers(disabledWithoutDocker = true)
class OutboxEndToEndTest {

    @BeforeEach
    void empty() {
        ShopDb.reset();
    }

    // region end-to-end
    @Test
    void anEventDeliveredTwiceAwardsPointsOnce() throws Exception {
        String topic = TestKafka.newTopic("order-events", 2);
        TestKafka.createTopic(topic + "-dlt", 2);
        UUID eventId = new OrderPlacement(ShopDb.jdbc(), ShopDb.tx()).place("ord-1", "c-42", 349_900);

        try (KafkaProducer<String, String> producer = TestKafka.producer()) {
            OutboxRelay relay = new OutboxRelay(ShopDb.jdbc(), ShopDb.tx(), producer, topic);
            ShopDb.jdbc().execute("ALTER TABLE outbox ADD CONSTRAINT crash CHECK (published_at IS NULL)");
            try {
                assertThatThrownBy(() -> relay.publishBatch(10)).isInstanceOf(DataIntegrityViolationException.class);
            } finally {
                ShopDb.jdbc().execute("ALTER TABLE outbox DROP CONSTRAINT crash");
            }
            assertThat(relay.publishBatch(10)).isEqualTo(1);
        }

        try (KafkaConsumer<String, String> reader = TestKafka.consumer(TestKafka.newGroup())) {
            reader.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> records = TestKafka.read(reader, 2);
            assertThat(records).extracting(ConsumerRecord::offset).containsExactly(0L, 1L);   // two records
            assertThat(records).extracting(r -> new String(r.headers().lastHeader(OutboxRelay.EVENT_ID_HEADER).value(),
                    StandardCharsets.UTF_8)).containsOnly(eventId.toString());              // one event
        }

        IdempotentPointsLedger ledger = new IdempotentPointsLedger(ShopDb.jdbc(), ShopDb.tx());
        AtomicInteger deliveries = new AtomicInteger();
        PointsLedger counting = (id, event) -> {
            deliveries.incrementAndGet();
            return ledger.award(id, event);
        };
        AnnotationConfigApplicationContext context = ListenerContexts.start(topic, TestKafka.newGroup(), counting, KafkaErrorHandling.class);
        try {
            TestKafka.until(Duration.ofSeconds(60), Thread::onSpinWait, () -> deliveries.get() == 2);
        } finally {
            context.close();
        }
        assertThat(ShopDb.jdbc().queryForObject("SELECT points FROM loyalty_points WHERE customer_id = 'c-42'", Long.class))
                .isEqualTo(34);
    }
    // endregion end-to-end
}
