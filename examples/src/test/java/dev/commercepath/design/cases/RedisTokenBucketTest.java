package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class RedisTokenBucketTest {

    final List<LettuceConnectionFactory> connections = new ArrayList<>();

    /** One running copy of the service, with its own connection to the shared Redis. */
    RedisTokenBucket instance(int capacity, double perSecond) {
        LettuceConnectionFactory connection = CasesRedis.connect();
        connections.add(connection);
        return new RedisTokenBucket(new StringRedisTemplate(connection), capacity, perSecond, true);
    }

    @BeforeEach
    void emptyRedis() {
        LettuceConnectionFactory connection = CasesRedis.connect();
        CasesRedis.flush(new StringRedisTemplate(connection));
        connection.destroy();
    }

    @AfterEach
    void close() {
        connections.forEach(LettuceConnectionFactory::destroy);
    }

    // region shared-test
    @Test
    void twoInstancesShareOneLimitEvenWhenRequestsArriveTogether() throws Exception {
        RedisTokenBucket first = instance(10, 0.001);    // refills so slowly that no token arrives during the test
        RedisTokenBucket second = instance(10, 0.001);

        List<RedisTokenBucket.Decision> decisions = Together.run(40,
                i -> () -> (i % 2 == 0 ? first : second).tryAcquire("customer-1"));

        assertThat(decisions).filteredOn(RedisTokenBucket.Decision::allowed).hasSize(10);
        assertThat(decisions).filteredOn(d -> !d.allowed())
                .allSatisfy(d -> assertThat(d.retryAfter()).isPositive());
    }

    @Test
    void eachClientHasItsOwnBucketAndItExpires() {
        RedisTokenBucket limiter = instance(2, 0.001);
        StringRedisTemplate redis = new StringRedisTemplate(connections.getFirst());

        limiter.tryAcquire("customer-1");
        limiter.tryAcquire("customer-1");

        assertThat(limiter.tryAcquire("customer-1").allowed()).isFalse();
        assertThat(limiter.tryAcquire("customer-2").allowed()).isTrue();
        assertThat(redis.getExpire("rate:customer-1")).isPositive();   // an idle client's key does not stay for ever
    }

    @Test
    void tokensComeBackWithTime() throws Exception {
        RedisTokenBucket limiter = instance(2, 100);       // 100 a second: one every 10 ms

        limiter.tryAcquire("customer-1");
        limiter.tryAcquire("customer-1");
        Thread.sleep(50);

        assertThat(limiter.tryAcquire("customer-1").allowed()).isTrue();
    }
    // endregion shared-test
}
