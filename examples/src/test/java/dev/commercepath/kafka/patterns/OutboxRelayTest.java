package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.kafka.TestKafka;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The relay against PostgreSQL, with Kafka's MockProducer standing in for the broker. */
@Testcontainers(disabledWithoutDocker = true)
class OutboxRelayTest {

    OrderPlacement placement = new OrderPlacement(ShopDb.jdbc(), ShopDb.tx());

    @BeforeEach
    void empty() {
        ShopDb.reset();
    }

    static MockProducer<String, String> acknowledgingBroker() {
        return new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
    }

    static MockProducer<String, String> slowBroker() {   // a send waits until the test completes or fails it
        return new MockProducer<>(false, null, new StringSerializer(), new StringSerializer());
    }

    OutboxRelay relay(MockProducer<String, String> producer) {
        return new OutboxRelay(ShopDb.jdbc(), ShopDb.tx(), producer, "order-events");
    }

    static String eventId(ProducerRecord<String, String> record) {
        return new String(record.headers().lastHeader(OutboxRelay.EVENT_ID_HEADER).value(), StandardCharsets.UTF_8);
    }

    // region relay-test
    @Test
    void publishesOldestFirstWithTheOrderIdAsKeyAndTheEventIdAsAHeader() {
        UUID first = placement.place("ord-1", "c-42", 349_900);
        UUID second = placement.place("ord-2", "c-77", 120_000);
        MockProducer<String, String> broker = acknowledgingBroker();

        assertThat(relay(broker).publishBatch(10)).isEqualTo(2);
        assertThat(broker.history()).extracting(ProducerRecord::key).containsExactly("ord-1", "ord-2");
        assertThat(broker.history()).extracting(OutboxRelayTest::eventId).containsExactly(first.toString(), second.toString());
        assertThat(ShopDb.unpublished()).isZero();
        assertThat(relay(broker).publishBatch(10)).isZero();
    }

    @Test
    void aFailedSendStopsTheBatchSoNothingOvertakesIt() {
        placement.place("ord-1", "c-42", 349_900);
        placement.place("ord-2", "c-77", 120_000);
        MockProducer<String, String> broker = slowBroker();

        CompletableFuture<Integer> run = CompletableFuture.supplyAsync(() -> relay(broker).publishBatch(10));
        TestKafka.until(Duration.ofSeconds(10), Thread::onSpinWait, () -> broker.history().size() == 1);
        broker.errorNext(new TimeoutException("broker unreachable"));

        assertThat(run.join()).isZero();
        assertThat(broker.history()).extracting(ProducerRecord::key).containsExactly("ord-1");   // ord-2 not tried
        assertThat(ShopDb.unpublished()).isEqualTo(2);
    }
    // endregion relay-test

    // region duplicate-test
    @Test
    void aCrashBetweenTheSendAndTheMarkSendsTheSameEventAgain() {
        UUID eventId = placement.place("ord-1", "c-42", 349_900);
        MockProducer<String, String> broker = acknowledgingBroker();
        ShopDb.jdbc().execute("ALTER TABLE outbox ADD CONSTRAINT crash CHECK (published_at IS NULL)");   // the mark fails
        try {
            assertThatThrownBy(() -> relay(broker).publishBatch(10)).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            ShopDb.jdbc().execute("ALTER TABLE outbox DROP CONSTRAINT crash");
        }
        assertThat(ShopDb.unpublished()).isEqualTo(1);   // the send happened; the mark was rolled back

        assertThat(relay(broker).publishBatch(10)).isEqualTo(1);
        assertThat(broker.history()).extracting(OutboxRelayTest::eventId)
                .containsExactly(eventId.toString(), eventId.toString());   // two deliveries, one event
    }
    // endregion duplicate-test

    // region late-commit-test
    @Test
    void anEventThatCommitsAfterALaterOneIsStillPublished() throws Exception {
        MockProducer<String, String> broker = acknowledgingBroker();
        try (Connection slow = ShopDb.dataSource().getConnection(); Statement sql = slow.createStatement()) {
            slow.setAutoCommit(false);
            sql.execute("INSERT INTO orders VALUES ('ord-A', 'c-1', 100000)");
            sql.execute("""
                    INSERT INTO outbox (event_id, order_id, type, payload)
                    VALUES (gen_random_uuid(), 'ord-A', 'OrderPlaced', '{}')""");   // takes outbox id 1, not committed

            placement.place("ord-B", "c-2", 200_000);   // takes id 2 and commits first
            assertThat(relay(broker).publishBatch(10)).isEqualTo(1);

            slow.commit();
        }
        assertThat(relay(broker).publishBatch(10)).isEqualTo(1);   // id 1 is not skipped for being older than id 2
        assertThat(broker.history()).extracting(ProducerRecord::key).containsExactly("ord-B", "ord-A");
    }
    // endregion late-commit-test

    // region one-relay-test
    @Test
    void aSecondRelayDoesNothingWhileTheFirstIsSending() {
        placement.place("ord-1", "c-42", 349_900);
        MockProducer<String, String> firstBroker = slowBroker();
        MockProducer<String, String> secondBroker = acknowledgingBroker();

        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> relay(firstBroker).publishBatch(10));
        TestKafka.until(Duration.ofSeconds(10), Thread::onSpinWait, () -> firstBroker.history().size() == 1);

        assertThat(relay(secondBroker).publishBatch(10)).isZero();   // without the lock it would send ord-1 again
        assertThat(secondBroker.history()).isEmpty();

        firstBroker.completeNext();
        assertThat(first.join()).isEqualTo(1);
    }
    // endregion one-relay-test

}
