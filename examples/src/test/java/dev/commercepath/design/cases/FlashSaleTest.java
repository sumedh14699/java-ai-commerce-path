package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.design.cases.FlashSale.Result;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class FlashSaleTest {

    final LettuceConnectionFactory connection = CasesRedis.connect();
    final StringRedisTemplate redis = new StringRedisTemplate(connection);
    final JdbcTemplate jdbc = CasesDb.jdbc();
    final StockGate gate = new StockGate(redis);
    final FlashSale sale = new FlashSale(gate, jdbc, CasesDb.tx());

    @BeforeEach
    void stock() {
        jdbc.execute("TRUNCATE sale_stock, sale_orders");
        jdbc.update("INSERT INTO sale_stock (sku, available) VALUES ('TV-55', 20)");
    }

    @AfterEach
    void close() {
        CasesRedis.flush(redis);
        connection.destroy();
    }

    int available() {
        Integer left = jdbc.queryForObject("SELECT available FROM sale_stock WHERE sku = 'TV-55'", Integer.class);
        return left == null ? -1 : left;
    }

    // region sale-test
    @Test
    void twoHundredBuyersForTwentyUnitsAndOnlyTwentyReachTheDatabase() throws Exception {
        gate.open("TV-55", 20);

        List<Result> results = Together.run(200, i -> () -> sale.buy("TV-55", "customer-" + i));

        assertThat(results).filteredOn(r -> r == Result.BOUGHT).hasSize(20);
        assertThat(sale.databaseVisits).hasValue(20);   // 180 buyers were turned away by Redis
        assertThat(available()).isZero();
    }

    @Test
    void ifTheGateIsWrongTheDatabaseStillSellsOnlyWhatItHas() throws Exception {
        gate.open("TV-55", 25);                         // someone loaded the wrong number

        List<Result> results = Together.run(200, i -> () -> sale.buy("TV-55", "customer-" + i));

        assertThat(results).filteredOn(r -> r == Result.BOUGHT).hasSize(20);
        assertThat(sale.databaseVisits).hasValue(25);
        assertThat(available()).isZero();
    }
    // endregion sale-test

    // region retry-test
    @Test
    void aRetryAfterTheLastUnitIsToldItBoughtNotThatItIsSoldOut() {
        gate.open("TV-55", 1);

        assertThat(sale.buy("TV-55", "customer-1")).isEqualTo(Result.BOUGHT);
        assertThat(sale.buy("TV-55", "customer-1")).isEqualTo(Result.ALREADY_BOUGHT);   // a retry after a timeout
        assertThat(sale.buy("TV-55", "customer-2")).isEqualTo(Result.SOLD_OUT);
        assertThat(available()).isEqualTo(19);                                          // one unit sold, once
    }

    @Test
    void aPurchaseThatFailsGivesItsUnitBack() {
        gate.open("TV-55", 1);

        assertThatThrownBy(() -> sale.buy("TV-55", "customer-\u0000"))   // PostgreSQL text cannot hold a zero byte
                .isInstanceOf(DataAccessException.class);

        assertThat(sale.buy("TV-55", "customer-2")).isEqualTo(Result.BOUGHT);
    }

    @Test
    void aBuyerWhoseFirstAttemptDiedBeforeTheDatabaseGetsTheUnitOnRetry() {
        gate.open("TV-55", 1);
        assertThat(gate.tryEnter("TV-55", "customer-1")).isEqualTo(StockGate.Pass.IN);   // then the instance crashed

        assertThat(sale.buy("TV-55", "customer-2")).isEqualTo(Result.SOLD_OUT);   // the gate thinks the unit is gone
        assertThat(sale.buy("TV-55", "customer-1")).isEqualTo(Result.BOUGHT);     // the database still had it
    }
    // endregion retry-test
}
