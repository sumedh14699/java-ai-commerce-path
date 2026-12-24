package dev.commercepath.design.cases;

import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * A counter in Redis that lets only as many buyers through as there are units, so the database sees a few
 * requests instead of a few hundred thousand. It sheds load; the database still decides who buys.
 */
public final class StockGate {

    // region gate
    /** What the gate tells one buyer. */
    public enum Pass {
        /** A unit was taken for this buyer: go on to the database. */
        IN,
        /** Nothing is left, and this buyer never got a unit. */
        SOLD_OUT,
        /** This buyer was let in before: a retry or a second tab. Let the database answer; take no unit. */
        AGAIN
    }

    /**
     * KEYS[1] counts the units left, KEYS[2] is the set of buyers let in, ARGV[1] is this buyer. A unit is taken
     * only if one is left, so the counter never goes below zero and a unit given back is really back.
     */
    static final String TAKE_ONE = """
            local left = tonumber(redis.call('GET', KEYS[1]))
            if left == nil then return -1 end          -- no counter: the sale was never opened, or the key was lost
            if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then return 2 end
            if left <= 0 then return 0 end
            redis.call('DECR', KEYS[1])
            redis.call('SADD', KEYS[2], ARGV[1])
            return 1
            """;

    /** Puts a unit back and forgets the buyer, but never creates a counter that has gone missing. */
    static final String GIVE_BACK = """
            if redis.call('EXISTS', KEYS[1]) == 0 then return -1 end
            redis.call('INCR', KEYS[1])
            redis.call('SREM', KEYS[2], ARGV[1])
            return 1
            """;

    private static final RedisScript<Long> TAKE = RedisScript.of(TAKE_ONE, Long.class);
    private static final RedisScript<Long> BACK = RedisScript.of(GIVE_BACK, Long.class);

    private final StringRedisTemplate redis;

    public StockGate(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Before the sale: a counter set to the units on sale, with no expiry, and nobody let in yet. */
    public void open(String sku, int units) {
        redis.delete(enteredKey(sku));
        redis.opsForValue().set(stockKey(sku), Integer.toString(units));
    }

    public Pass tryEnter(String sku, String customerId) {
        Long answer = redis.execute(TAKE, keys(sku), customerId);
        if (answer == null || answer == -1) {
            throw missing(sku);
        }
        return answer == 1 ? Pass.IN : answer == 2 ? Pass.AGAIN : Pass.SOLD_OUT;
    }

    /** The buyer did not complete: put the unit back for someone else. */
    public void giveBack(String sku, String customerId) {
        Long answer = redis.execute(BACK, keys(sku), customerId);
        if (answer == null || answer == -1) {
            throw missing(sku);
        }
    }
    // endregion gate

    /** Both keys share the hash tag {sku}, so a Redis cluster keeps them in one slot and one script can use both. */
    static String stockKey(String sku) {
        return "sale:{" + sku + "}:stock";
    }

    static String enteredKey(String sku) {
        return "sale:{" + sku + "}:entered";
    }

    private static List<String> keys(String sku) {
        return List.of(stockKey(sku), enteredKey(sku));
    }

    private static IllegalStateException missing(String sku) {
        return new IllegalStateException("No stock counter for " + sku + ": reload it from the database");
    }
}
