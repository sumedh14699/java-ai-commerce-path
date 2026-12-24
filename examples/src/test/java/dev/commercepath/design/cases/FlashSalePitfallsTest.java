package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The tempting gate: a plain DECR, and "a result of 0 or more means you are in". */
@Testcontainers(disabledWithoutDocker = true)
class FlashSalePitfallsTest {

    final LettuceConnectionFactory connection = CasesRedis.connect();
    final StringRedisTemplate redis = new StringRedisTemplate(connection);

    @AfterEach
    void close() {
        CasesRedis.flush(redis);
        connection.destroy();
    }

    boolean plainEnter(String key) {
        Long left = redis.opsForValue().decrement(key);
        return left != null && left >= 0;
    }

    // region given-back-lost
    @Test
    void aUnitGivenBackAfterTheCounterWentNegativeIsLost() {
        redis.opsForValue().set("sale:stock:TV-55", "1");

        assertThat(plainEnter("sale:stock:TV-55")).isTrue();    // 0
        assertThat(plainEnter("sale:stock:TV-55")).isFalse();   // -1
        assertThat(plainEnter("sale:stock:TV-55")).isFalse();   // -2
        redis.opsForValue().increment("sale:stock:TV-55");      // the first buyer's payment failed: -1

        assertThat(plainEnter("sale:stock:TV-55")).isFalse();   // -2: the unit is never sold
    }
    // endregion given-back-lost

    // region missing-key
    @Test
    void aMissingCounterLooksLikeASoldOutSale() {
        int admitted = 0;
        for (int buyer = 0; buyer < 20; buyer++) {
            if (plainEnter("sale:stock:TV-55")) {               // the key was never set, or was evicted
                admitted++;
            }
        }
        assertThat(admitted).isZero();                          // the database still has every unit
    }
    // endregion missing-key
}
