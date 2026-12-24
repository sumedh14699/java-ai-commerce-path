package dev.commercepath.interview.java;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The same class after the review. It fixes the code, not the design: the counts still live in one JVM, so three
 * instances of the service would allow three times the limit. The answer to that is a row per use in the database.
 */
// region fixed
public final class CouponUsesFixed {

    /** A key with two parts. "C1" + "2X" and "C12" + "X" no longer meet. */
    public record Use(String customerId, String code) {
    }

    private final ConcurrentHashMap<Use, Integer> uses = new ConcurrentHashMap<>();
    private final int limitPerCustomer;

    public CouponUsesFixed(int limitPerCustomer) {
        this.limitPerCustomer = limitPerCustomer;
    }

    public boolean tryUse(String customerId, String code) {
        AtomicBoolean allowed = new AtomicBoolean();
        // compute runs the check and the update as one step for this key
        uses.compute(new Use(customerId, code), (use, used) -> {
            int count = used == null ? 0 : used;
            if (count >= limitPerCustomer) {
                return count;
            }
            allowed.set(true);
            return count + 1;
        });
        return allowed.get();
    }

    /** Rounds once, half up, to a whole paisa, as in the pricing lesson. */
    public long discountPaise(long pricePaise, int percent) {
        if (percent < 0 || percent > 100) {
            throw new IllegalArgumentException(
                    "percent must be 0 to 100, was " + percent);
        }
        return BigDecimal.valueOf(pricePaise)
                .multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    /** A copy: callers can neither change the counts nor trip over a write. */
    public Map<Use, Integer> usesSoFar() {
        return Map.copyOf(uses);
    }
}
// endregion fixed
