package dev.commercepath.design.cases;

import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * A counter in Redis that lets only as many buyers through as there are units, so the database sees a few
 * thousand requests instead of a few hundred thousand. It sheds load; the database still decides who buys.
 */
public final class StockGate {

    // region gate
    /** Takes a unit only if one is left. Never goes below zero, so a unit given back is really back. */
    static final String TAKE_ONE = """
            local left = tonumber(redis.call('GET', KEYS[1]))
            if left == nil then return -1 end          -- no counter: the sale was never opened, or the key was lost
            if left <= 0 then return 0 end
            redis.call('DECR', KEYS[1])
            return 1
            """;

    private static final RedisScript<Long> TAKE = RedisScript.of(TAKE_ONE, Long.class);

    private final StringRedisTemplate redis;

    public StockGate(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Before the sale: one counter per product, with no expiry, set to the units on sale. */
    public void open(String sku, int units) {
        redis.opsForValue().set(key(sku), Integer.toString(units));
    }

    public boolean tryEnter(String sku) {
        Long taken = redis.execute(TAKE, List.of(key(sku)));
        if (taken == null || taken == -1) {
            throw new IllegalStateException("No stock counter for " + sku + ": reload it from the database");
        }
        return taken == 1;
    }

    /** The buyer did not complete: put the unit back for someone else. */
    public void giveBack(String sku) {
        redis.opsForValue().increment(key(sku));
    }
    // endregion gate

    static String key(String sku) {
        return "sale:stock:" + sku;
    }
}
