package dev.commercepath.commerce.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.cart.StockHolds.Reservation;
import dev.commercepath.commerce.cart.StockHolds.Reservation.Held;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class StockHoldsTest {

    /** Noon in India, as an instant. The tests pass the time in, so none of them waits for a clock. */
    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final Duration TEN_MINUTES = Duration.ofMinutes(10);

    StockHolds holds = CartDb.shelf(Map.of("TR2-BLK-9", 3, "SOCK-M", 10));

    @Test
    void aHoldSetsStockAsideUntilItIsPaidFor() {
        Reservation held = holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        assertThat(held).isEqualTo(new Held("O-1", NOON.plus(TEN_MINUTES)));
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);

        assertThat(holds.confirm("O-1")).isTrue();
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
        assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(1);
        assertThat(CartDb.reserved("TR2-BLK-9")).isZero();
    }

    @Test
    void ifAnyLineFallsShortNothingIsHeld() {
        Reservation answer = holds.reserve("O-1", Map.of("SOCK-M", 2, "TR2-BLK-9", 4), NOON, TEN_MINUTES);

        assertThat(answer).isEqualTo(new Reservation.OutOfStock("TR2-BLK-9", 4, 3));
        // the socks line ran first and was rolled back with the rest
        assertThat(holds.available("SOCK-M")).isEqualTo(10);
        assertThat(CartDb.jdbc().queryForObject("SELECT count(*) FROM stock_holds", Integer.class)).isZero();
    }

    @Test
    void aSkuTheStockTableHasNeverSeenIsABugNotAShortage() {
        assertThatThrownBy(() -> holds.reserve("O-1", Map.of("SOCK-M", 1, "NOPE", 1), NOON, TEN_MINUTES))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("stock_holds_sku_fkey");
        assertThat(holds.available("SOCK-M")).isEqualTo(10);
    }

    @Test
    void aRetryOfTheSameOrderHoldsNothingMore() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        Reservation retry = holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON.plusSeconds(30), TEN_MINUTES);

        assertThat(retry).isEqualTo(new Held("O-1", NOON.plus(TEN_MINUTES)));   // the first hold, unchanged
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
    }

    @Test
    void theSweeperReleasesOnlyHoldsThatHaveRunOut() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        holds.reserve("O-2", Map.of("TR2-BLK-9", 1), NOON.plus(Duration.ofMinutes(5)), TEN_MINUTES);

        assertThat(holds.expire(NOON.plus(Duration.ofMinutes(12)), 100)).isEqualTo(1);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(2);
        assertThat(holds.confirm("O-1")).isFalse();
        assertThat(holds.confirm("O-2")).isTrue();
    }

    @Test
    void aHoldPastItsTimeCanBeConfirmedUntilTheSweeperRuns() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);

        // payment came back late, but the pair was still set aside, so nobody else has it
        assertThat(holds.confirm("O-1")).isTrue();
        assertThat(holds.expire(NOON.plus(Duration.ofHours(1)), 100)).isZero();
        assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(2);
    }

    @Test
    void releasingTwiceGivesTheStockBackOnce() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        assertThat(holds.release("O-1")).isTrue();
        assertThat(holds.release("O-1")).isFalse();
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(3);
    }

    @Test
    void theLastPairsGoToExactlyAsManyShoppers() throws Exception {
        List<Callable<Reservation>> shoppers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String order = "O-" + i;
            shoppers.add(() -> holds.reserve(order, Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES));
        }

        List<Reservation> answers = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            for (Future<Reservation> answer : pool.invokeAll(shoppers)) {
                answers.add(answer.get());
            }
        }

        assertThat(answers).filteredOn(Held.class::isInstance).hasSize(3);
        assertThat(CartDb.reserved("TR2-BLK-9")).isEqualTo(3);
        assertThat(holds.available("TR2-BLK-9")).isZero();
    }

    // region race
    @Test
    void whenAConfirmAndTheSweeperRaceExactlyOneWins() throws Exception {
        for (int round = 0; round < 25; round++) {
            holds = CartDb.shelf(Map.of("TR2-BLK-9", 3));
            holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);
            CountDownLatch start = new CountDownLatch(1);

            boolean confirmed;
            int released;
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<Boolean> confirm = pool.submit(() -> {
                    start.await();
                    return holds.confirm("O-1");
                });
                Future<Integer> sweep = pool.submit(() -> {
                    start.await();
                    return holds.expire(NOON.plus(Duration.ofMinutes(11)), 100);
                });
                start.countDown();
                confirmed = confirm.get();
                released = sweep.get();
            }

            assertThat(confirmed).isNotEqualTo(released == 1);
            assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(confirmed ? 1 : 3);
            assertThat(CartDb.reserved("TR2-BLK-9")).isZero();
        }
    }
    // endregion race
}
