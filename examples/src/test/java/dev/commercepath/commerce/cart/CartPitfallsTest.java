package dev.commercepath.commerce.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class CartPitfallsTest {

    static final Instant NOON = StockHoldsTest.NOON;
    static final Duration TEN_MINUTES = StockHoldsTest.TEN_MINUTES;

    final StockHolds holds = CartDb.shelf(Map.of("TR2-BLK-9", 2));
    final JdbcTemplate jdbc = CartDb.jdbc();

    // region confirm-any-status
    @Test
    void aConfirmThatIgnoresTheStatusPutsSomeoneElsesPairBackOnSale() {
        holds.reserve("O-A", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        holds.reserve("O-B", Map.of("TR2-BLK-9", 1), NOON.plus(Duration.ofMinutes(8)), TEN_MINUTES);
        // A ran out and was released
        holds.expire(NOON.plus(Duration.ofMinutes(11)), 100);

        // A's payment arrives late, and this confirm does not check that A is still HELD
        jdbc.update("UPDATE stock_holds SET status = 'SOLD' WHERE order_ref = 'O-A'");
        jdbc.update("UPDATE stock SET on_hand = on_hand - 1, reserved = reserved - 1 WHERE sku = 'TR2-BLK-9'");

        // one pair left on the shelf, and B holds it, yet the shop now offers it to everyone
        assertThat(CartDb.onHand("TR2-BLK-9")).isEqualTo(1);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM stock_holds WHERE order_ref = 'O-B'", String.class))
                .isEqualTo("HELD");
    }
    // endregion confirm-any-status

    // region sweep-any-status
    @Test
    void aSweeperThatIgnoresTheStatusStopsAtTheCheck() {
        holds.reserve("O-A", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        holds.confirm("O-A");

        // this sweeper releases every hold that has run out, sold or not
        assertThatThrownBy(() -> CartDb.tx().executeWithoutResult(status -> {
            jdbc.update("UPDATE stock_holds SET status = 'RELEASED' WHERE expires_at <= ?",
                    NOON.plus(Duration.ofMinutes(11)).atOffset(ZoneOffset.UTC));
            jdbc.update("UPDATE stock SET reserved = reserved - 1 WHERE sku = 'TR2-BLK-9'");
        })).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("stock_reserved_check");

        // the CHECK refused a negative count, so it fails on every run until someone fixes it
        assertThat(CartDb.reserved("TR2-BLK-9")).isZero();
    }
    // endregion sweep-any-status
}
