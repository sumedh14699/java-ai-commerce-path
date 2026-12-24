package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.design.cases.StockGate.Pass;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class StockGateTest {

    final LettuceConnectionFactory connection = CasesRedis.connect();
    final StringRedisTemplate redis = new StringRedisTemplate(connection);
    final StockGate gate = new StockGate(redis);

    @AfterEach
    void close() {
        CasesRedis.flush(redis);
        connection.destroy();
    }

    // region gate-test
    @Test
    void refusalsDoNotPushTheCounterBelowZeroSoAGivenBackUnitIsReallyBack() {
        gate.open("TV-55", 1);

        assertThat(gate.tryEnter("TV-55", "customer-1")).isEqualTo(Pass.IN);
        assertThat(gate.tryEnter("TV-55", "customer-2")).isEqualTo(Pass.SOLD_OUT);
        assertThat(gate.tryEnter("TV-55", "customer-3")).isEqualTo(Pass.SOLD_OUT);
        assertThat(redis.opsForValue().get(StockGate.stockKey("TV-55"))).isEqualTo("0");

        gate.giveBack("TV-55", "customer-1");                                  // the first buyer's payment failed
        assertThat(gate.tryEnter("TV-55", "customer-2")).isEqualTo(Pass.IN);   // the next buyer gets that unit
    }

    @Test
    void aBuyerLetInBeforeIsLetInAgainWithoutTakingASecondUnit() {
        gate.open("TV-55", 1);

        assertThat(gate.tryEnter("TV-55", "customer-1")).isEqualTo(Pass.IN);
        assertThat(gate.tryEnter("TV-55", "customer-1")).isEqualTo(Pass.AGAIN);   // a retry: the database answers it
        assertThat(redis.opsForValue().get(StockGate.stockKey("TV-55"))).isEqualTo("0");
    }

    @Test
    void aMissingCounterIsAnErrorNotASoldOutSaleAndGivingBackDoesNotInventOne() {
        assertThatThrownBy(() -> gate.tryEnter("TV-55", "customer-1")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> gate.giveBack("TV-55", "customer-1")).isInstanceOf(IllegalStateException.class);
        assertThat(redis.hasKey(StockGate.stockKey("TV-55"))).isFalse();
    }
    // endregion gate-test
}
