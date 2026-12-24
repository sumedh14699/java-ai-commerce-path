package dev.commercepath.commerce.cart;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** TEMPORARY: a dry run of the lesson exercise. Delete before merging. */
@Testcontainers(disabledWithoutDocker = true)
class ExerciseDryRunCartTest {

    static final Instant NOON = StockHoldsTest.NOON;
    static final Duration TEN_MINUTES = StockHoldsTest.TEN_MINUTES;

    final StockHolds holds = CartDb.shelf(Map.of("TR2-BLK-9", 5));
    final JdbcTemplate jdbc = CartDb.jdbc();

    Optional<Instant> extendOnce(String orderRef, Instant now, Duration more) {
        jdbc.execute("ALTER TABLE stock_holds ADD COLUMN IF NOT EXISTS extended boolean NOT NULL DEFAULT false");
        // one statement: a sweeper that locked the row first leaves it RELEASED, and this
        // update then re-checks its WHERE against that and changes nothing
        return jdbc.query("""
                UPDATE stock_holds SET expires_at = expires_at + make_interval(secs => ?), extended = true
                WHERE order_ref = ? AND status = 'HELD' AND expires_at > ? AND NOT extended
                RETURNING expires_at""",
                (row, n) -> row.getObject(1, OffsetDateTime.class).toInstant(),
                (double) more.toSeconds(), orderRef, now.atOffset(ZoneOffset.UTC)).stream().findFirst();
    }

    Instant expiryOf(String orderRef) {
        return jdbc.queryForObject("SELECT expires_at FROM stock_holds WHERE order_ref = ?",
                (row, n) -> row.getObject(1, OffsetDateTime.class).toInstant(), orderRef);
    }

    @Test
    void extendOnceDryRun() {
        Duration five = Duration.ofMinutes(5);
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        assertThat(extendOnce("O-1", NOON.plus(Duration.ofMinutes(8)), five)).contains(NOON.plus(Duration.ofMinutes(15)));
        assertThat(holds.expire(NOON.plus(Duration.ofMinutes(12)), 100)).isZero();

        assertThat(extendOnce("O-1", NOON.plus(Duration.ofMinutes(9)), five)).isEmpty();
        assertThat(expiryOf("O-1")).isEqualTo(NOON.plus(Duration.ofMinutes(15)));

        holds.reserve("O-2", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        assertThat(extendOnce("O-2", NOON.plus(Duration.ofMinutes(11)), five)).isEmpty();

        holds.reserve("O-3", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        holds.release("O-3");
        assertThat(extendOnce("O-3", NOON.plusSeconds(60), five)).isEmpty();

        holds.reserve("O-4", Map.of("TR2-BLK-9", 1), NOON, TEN_MINUTES);
        holds.confirm("O-4");
        assertThat(extendOnce("O-4", NOON.plusSeconds(60), five)).isEmpty();

        assertThat(holds.available("TR2-BLK-9")).isEqualTo(2);
        assertThat(holds.expire(NOON.plus(Duration.ofMinutes(16)), 100)).isEqualTo(2);
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(4);
    }
}
