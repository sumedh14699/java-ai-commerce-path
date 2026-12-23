package dev.commercepath.java.collections;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Helpers that make BigDecimal amounts safe to use in sets and as map keys. */
public final class Money {

    /** Rupee amounts have two decimal places. */
    public static final int SCALE = 2;

    private Money() {
    }

    // region normalise
    /**
     * BigDecimal.equals compares value <em>and</em> scale, so 499.0 and 499.00 are different
     * keys. Give every amount the same scale at the edge of the system. UNNECESSARY makes
     * this throw instead of silently rounding an amount like 499.005.
     */
    public static BigDecimal normalise(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }
    // endregion normalise

    /** Distinct amounts, treating 499.0 and 499.00 as the same. */
    public static Set<BigDecimal> distinctAmounts(Collection<BigDecimal> amounts) {
        Set<BigDecimal> distinct = new HashSet<>();
        for (BigDecimal amount : amounts) {
            distinct.add(normalise(amount));
        }
        return distinct;
    }
}
