package dev.commercepath.spring.caching;

import java.time.Duration;
import java.util.function.DoubleSupplier;
import org.springframework.data.redis.cache.RedisCacheWriter;

// region jitter
/**
 * Entries written together, after a deploy or a bulk import, would also expire together and send their
 * readers to the database at the same moment. This gives each entry a lifetime of base plus or minus a random
 * share of up to spread, so the expiries are spread out.
 *
 * @param random returns a number from 0 (inclusive) to 1 (exclusive); a test passes a fixed one
 */
public record JitteredTtl(Duration base, double spread, DoubleSupplier random) implements RedisCacheWriter.TtlFunction {

    public JitteredTtl {
        if (base.isNegative() || base.isZero()) {
            throw new IllegalArgumentException("base must be positive");
        }
        if (spread < 0 || spread >= 1) {
            throw new IllegalArgumentException("spread must be at least 0 and less than 1");
        }
    }

    @Override
    public Duration getTimeToLive(Object key, Object value) {
        double factor = 1 + spread * (2 * random.getAsDouble() - 1);   // from 1 - spread up to 1 + spread
        return Duration.ofMillis(Math.round(base.toMillis() * factor));
    }
}
// endregion jitter
