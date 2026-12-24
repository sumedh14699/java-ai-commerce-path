package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

        assertThat(gate.tryEnter("TV-55")).isTrue();
        assertThat(gate.tryEnter("TV-55")).isFalse();
        assertThat(gate.tryEnter("TV-55")).isFalse();
        assertThat(redis.opsForValue().get(StockGate.key("TV-55"))).isEqualTo("0");

        gate.giveBack("TV-55");                        // the first buyer's payment failed
        assertThat(gate.tryEnter("TV-55")).isTrue();   // the next buyer gets that unit
    }

    @Test
    void aMissingCounterIsAnErrorNotASoldOutSale() {
        assertThatThrownBy(() -> gate.tryEnter("TV-55")).isInstanceOf(IllegalStateException.class);
    }
    // endregion gate-test
}
