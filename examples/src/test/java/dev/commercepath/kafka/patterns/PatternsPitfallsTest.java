package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.testcontainers.junit.jupiter.Testcontainers;

/** What the patterns prevent: each test is the tempting shortcut, and the failure it leads to. */
@Testcontainers(disabledWithoutDocker = true)
class PatternsPitfallsTest {

    MockProducer<String, String> broker = new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());

    @BeforeEach
    void empty() {
        ShopDb.reset();
    }

    static int orders() {
        Integer count = ShopDb.jdbc().queryForObject("SELECT count(*) FROM orders", Integer.class);
        return count == null ? 0 : count;
    }

    // region dual-write
    @Test
    void sendingInsideTheTransactionAnnouncesAnOrderThatWasRolledBack() {
        assertThatThrownBy(() -> ShopDb.tx().executeWithoutResult(status -> {
            ShopDb.jdbc().update("INSERT INTO orders VALUES ('ord-1', 'c-42', 349900)");
            try {
                broker.send(new ProducerRecord<>("order-events", "ord-1", "OrderPlaced")).get(30, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            ShopDb.jdbc().update("INSERT INTO orders VALUES ('ord-1', 'c-42', 349900)");   // fails: the tx rolls back
        })).isInstanceOf(DuplicateKeyException.class);

        assertThat(orders()).isZero();
        assertThat(broker.history()).hasSize(1);   // consumers were told about an order that does not exist
    }

    @Test
    void sendingAfterTheCommitLosesTheEventWhenTheSendFails() {
        ShopDb.tx().executeWithoutResult(status ->
                ShopDb.jdbc().update("INSERT INTO orders VALUES ('ord-1', 'c-42', 349900)"));
        broker.sendException = new TimeoutException("broker unreachable");

        // MockProducer throws from send(); a real producer may also report it later, through the future.
        assertThatThrownBy(() -> broker.send(new ProducerRecord<>("order-events", "ord-1", "OrderPlaced")).get())
                .isInstanceOf(TimeoutException.class);
        assertThat(orders()).isEqualTo(1);   // the order exists, and nothing will ever announce it
    }
    // endregion dual-write

    // region last-id
    @Test
    void readingRowsAfterTheLastIdSeenSkipsALateCommit() throws Exception {
        OrderPlacement placement = new OrderPlacement(ShopDb.jdbc(), ShopDb.tx());
        long lastSeen;
        try (Connection slow = ShopDb.dataSource().getConnection(); Statement sql = slow.createStatement()) {
            slow.setAutoCommit(false);
            sql.execute("INSERT INTO orders VALUES ('ord-A', 'c-1', 100000)");
            sql.execute("""
                    INSERT INTO outbox (event_id, order_id, type, payload)
                    VALUES (gen_random_uuid(), 'ord-A', 'OrderPlaced', '{}')""");   // id 1, not yet committed
            placement.place("ord-B", "c-2", 200_000);                            // id 2, committed
            Long max = ShopDb.jdbc().queryForObject("SELECT max(id) FROM outbox", Long.class);
            lastSeen = max == null ? 0 : max;
            slow.commit();
        }

        List<String> afterLastSeen = ShopDb.jdbc().queryForList(
                "SELECT order_id FROM outbox WHERE id > ? ORDER BY id", String.class, lastSeen);
        assertThat(lastSeen).isEqualTo(2);
        assertThat(afterLastSeen).isEmpty();   // ord-A has id 1, so this reader never sees it
    }
    // endregion last-id

    // region check-then-insert
    @Test
    void checkingForTheEventIdBeforeInsertingLetsTwoDeliveriesThrough() throws Exception {
        // The shortcut: a log of handled events with no unique key, checked with a SELECT first.
        ShopDb.jdbc().execute("DROP TABLE IF EXISTS handled_events; CREATE TABLE handled_events (event_id uuid NOT NULL)");
        try (Connection a = ShopDb.dataSource().getConnection(); Connection b = ShopDb.dataSource().getConnection()) {
            a.setAutoCommit(false);
            b.setAutoCommit(false);
            boolean aSawIt = seen(a);
            boolean bSawIt = seen(b);   // b checks before a commits
            award(a);
            a.commit();
            award(b);
            b.commit();

            assertThat(aSawIt).isFalse();
            assertThat(bSawIt).isFalse();
        }
        Long points = ShopDb.jdbc().queryForObject("SELECT points FROM loyalty_points WHERE customer_id = 'c-42'", Long.class);
        assertThat(points).isEqualTo(68);   // 34 twice: the check could not see the other delivery
    }

    static final UUID EVENT = UUID.fromString("11111111-1111-1111-1111-111111111111");

    static boolean seen(Connection connection) throws Exception {
        try (PreparedStatement check = connection.prepareStatement("SELECT 1 FROM handled_events WHERE event_id = ?")) {
            check.setObject(1, EVENT);
            try (ResultSet rs = check.executeQuery()) {
                return rs.next();
            }
        }
    }

    static void award(Connection connection) throws Exception {
        try (PreparedStatement log = connection.prepareStatement("INSERT INTO handled_events VALUES (?)");
                Statement sql = connection.createStatement()) {
            log.setObject(1, EVENT);
            log.executeUpdate();
            sql.execute("""
                    INSERT INTO loyalty_points VALUES ('c-42', 34)
                    ON CONFLICT (customer_id) DO UPDATE SET points = loyalty_points.points + 34""");
        }
    }
    // endregion check-then-insert
}
