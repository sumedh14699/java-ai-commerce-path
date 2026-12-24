package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class IdempotentPointsLedgerTest {

    IdempotentPointsLedger ledger = new IdempotentPointsLedger(ShopDb.jdbc(), ShopDb.tx());
    OrderPlaced order = new OrderPlaced("ord-1", "c-42", 349_900);

    @BeforeEach
    void empty() {
        ShopDb.reset();
    }

    static long points(String customerId) {
        Long points = ShopDb.jdbc().queryForObject(
                "SELECT coalesce(sum(points), 0) FROM loyalty_points WHERE customer_id = ?", Long.class, customerId);
        return points == null ? 0 : points;
    }

    // region award-test
    @Test
    void theSameEventTwiceAwardsPointsOnce() {
        String eventId = UUID.randomUUID().toString();

        assertThat(ledger.award(eventId, order)).isTrue();
        assertThat(ledger.award(eventId, order)).isFalse();
        assertThat(points("c-42")).isEqualTo(34);   // ₹3,499 earns 34 points
    }

    @Test
    void theSameEventOnEightThreadsAtOnceAwardsPointsOnce() throws Exception {
        String eventId = UUID.randomUUID().toString();
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<Boolean>> deliveries = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                deliveries.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return ledger.award(eventId, order);
                }, pool));
            }
            start.countDown();
        }

        assertThat(deliveries).filteredOn(CompletableFuture::join).hasSize(1);
        assertThat(points("c-42")).isEqualTo(34);
    }

    @Test
    void differentEventsForTheSameCustomerAddUp() {
        ledger.award(UUID.randomUUID().toString(), order);
        ledger.award(UUID.randomUUID().toString(), new OrderPlaced("ord-2", "c-42", 120_000));

        assertThat(points("c-42")).isEqualTo(34 + 12);
    }
    // endregion award-test
}
