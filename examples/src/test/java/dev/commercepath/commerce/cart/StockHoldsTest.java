package dev.commercepath.commerce.cart;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.cart.StockHolds.Reservation;
import dev.commercepath.commerce.cart.StockHolds.Reservation.Held;
import dev.commercepath.commerce.cart.StockHolds.Status;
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
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class StockHoldsTest {

    /** Noon in India, as an instant. The tests pass the time in, so none of them waits for a clock. */
    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final Duration TEN_MINUTES = Duration.ofMinutes(10);
    static final Instant LATER = NOON.plus(Duration.ofMinutes(11));

    StockHolds holds = CartDb.shelf(Map.of("TR2-BLK-9", 3, "SOCK-M", 10));

    @Test
    void aHoldSetsStockAsideUntilItIsPaidFor() {
        Reservation held = holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        assertThat(held).isEqualTo(new Held("O-1", NOON.plus(TEN_MINUTES)));
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);

        assertThat(holds.confirm("O-1")).isEqualTo(Status.SOLD);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
        assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(1);
        assertThat(CartDb.reserved("TR2-BLK-9")).isZero();
    }

    // region all-or-nothing
    @Test
    void ifAnyLineFallsShortNothingIsHeld() {
        Reservation answer = holds.reserve("O-1", Map.of("SOCK-M", 2, "TR2-BLK-9", 4), NOON, TEN_MINUTES);

        assertThat(answer).isEqualTo(new Reservation.OutOfStock("TR2-BLK-9", 4, 3));
        // the socks line ran first and was rolled back too, with the order row
        assertThat(holds.available("SOCK-M")).isEqualTo(10);
        assertThat(CartDb.jdbc().queryForObject("SELECT count(*) FROM stock_holds", Integer.class)).isZero();
        assertThat(holds.reserve("O-1", Map.of("SOCK-M", 2), NOON, TEN_MINUTES)).isInstanceOf(Held.class);
    }
    // endregion all-or-nothing

    @Test
    void aSkuWithNoStockRowHasNoStock() {
        assertThat(holds.reserve("O-1", Map.of("NOPE", 1), NOON, TEN_MINUTES))
                .isEqualTo(new Reservation.OutOfStock("NOPE", 1, 0));
    }

    // region retry
    @Test
    void aRetryOfTheSameOrderHoldsNothingMore() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        Reservation retry = holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON.plusSeconds(30), TEN_MINUTES);

        // the first hold, unchanged
        assertThat(retry).isEqualTo(new Held("O-1", NOON.plus(TEN_MINUTES)));
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
    }

    @Test
    void aRetryAfterTheHoldEndedSaysSoInsteadOfHeld() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);
        holds.release("O-1");

        assertThat(holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES))
                .isEqualTo(new Reservation.Finished("O-1", Status.RELEASED));
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(3);
    }

    @Test
    void aRetryWithOtherLinesIsRefused() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        assertThat(holds.reserve("O-1", Map.of("TR2-BLK-9", 2, "SOCK-M", 1), NOON, TEN_MINUTES))
                .isEqualTo(new Reservation.OtherLines("O-1", Map.of("TR2-BLK-9", 2)));
        assertThat(holds.available("SOCK-M")).isEqualTo(10);
    }
    // endregion retry

    @Test
    void aRepeatedPaymentEventSeesSoldAgainAndSellsOnce() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        assertThat(holds.confirm("O-1")).isEqualTo(Status.SOLD);
        assertThat(holds.confirm("O-1")).isEqualTo(Status.SOLD);
        assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(1);
    }

    // region late-payment
    @Test
    void theSweeperReleasesOnlyHoldsThatHaveRunOut() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        holds.reserve("O-2", Map.of("TR2-BLK-9", 1), NOON.plus(Duration.ofMinutes(5)), TEN_MINUTES);

        assertThat(holds.expire(NOON.plus(Duration.ofMinutes(12)), 100)).isEqualTo(1);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(2);
        // too late: the payment needs a refund
        assertThat(holds.confirm("O-1")).isEqualTo(Status.RELEASED);
        assertThat(holds.confirm("O-2")).isEqualTo(Status.SOLD);
    }
    // endregion late-payment

    // region whole-orders
    @Test
    void theSweeperReleasesWholeOrdersNeverHalfOfOne() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1, "SOCK-M", 2), NOON, TEN_MINUTES);
        holds.reserve("O-2", Map.of("TR2-BLK-9", 1), NOON.plusSeconds(1), TEN_MINUTES);

        // a batch of one is one order, with both its lines
        assertThat(holds.expire(LATER, 1)).isEqualTo(1);

        assertThat(holds.available("SOCK-M")).isEqualTo(10);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(2);
        assertThat(holds.confirm("O-1")).isEqualTo(Status.RELEASED);
        assertThat(holds.expire(LATER, 1)).isEqualTo(1);
        assertThat(holds.expire(LATER, 1)).isZero();
    }
    // endregion whole-orders

    // region past-its-time
    @Test
    void aHoldPastItsTimeCanBeConfirmedUntilTheSweeperRuns() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);

        // a late payment, but the pair was still set aside: nobody else has it
        assertThat(holds.confirm("O-1")).isEqualTo(Status.SOLD);
        assertThat(holds.expire(NOON.plus(Duration.ofHours(1)), 100)).isZero();
        assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(2);
    }
    // endregion past-its-time

    @Test
    void aSoldOrderCannotBeReleased() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);
        holds.confirm("O-1");

        // giving stock back after a sale is a return, with its own steps
        assertThat(holds.release("O-1")).isEqualTo(Status.SOLD);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
    }

    @Test
    void releasingTwiceGivesTheStockBackOnce() {
        holds.reserve("O-1", Map.of("TR2-BLK-9", 2), NOON, TEN_MINUTES);

        assertThat(holds.release("O-1")).isEqualTo(Status.RELEASED);
        assertThat(holds.release("O-1")).isEqualTo(Status.RELEASED);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(3);
    }

    // region last-pairs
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
    // endregion last-pairs

    // region race
    @Test
    void whenAConfirmAndTheSweeperRaceExactlyOneWinsTheWholeOrder() throws Exception {
        for (int round = 0; round < 25; round++) {
            holds = CartDb.shelf(Map.of("TR2-BLK-9", 3, "SOCK-M", 10));
            holds.reserve("O-1", Map.of("TR2-BLK-9", 2, "SOCK-M", 4), NOON, TEN_MINUTES);
            CountDownLatch start = new CountDownLatch(1);

            Status confirmed;
            int released;
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<Status> confirm = pool.submit(() -> {
                    start.await();
                    return holds.confirm("O-1");
                });
                Future<Integer> sweep = pool.submit(() -> {
                    start.await();
                    return holds.expire(LATER, 100);
                });
                start.countDown();
                confirmed = confirm.get();
                released = sweep.get();
            }

            boolean sold = confirmed == Status.SOLD;
            assertThat(sold).isNotEqualTo(released == 1);
            // both lines went the same way
            assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(sold ? 1 : 3);
            assertThat(CartDb.onHand("SOCK-M")).isEqualTo(sold ? 6 : 10);
            assertThat(CartDb.reserved("TR2-BLK-9") + CartDb.reserved("SOCK-M")).isZero();
        }
    }
    // endregion race
}
