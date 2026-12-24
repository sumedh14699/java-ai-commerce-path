package dev.commercepath.interview.java;

import java.util.HashMap;
import java.util.Map;

/**
 * Code as a candidate might be handed it in a review round. It compiles, and a test that uses one coupon once
 * passes. One instance serves every request, as a Spring singleton bean would. Find what is wrong.
 */
// region under-review
public class CouponUses {

    private final Map<String, Integer> uses = new HashMap<>();
    private final int limitPerCustomer;

    public CouponUses(int limitPerCustomer) {
        this.limitPerCustomer = limitPerCustomer;
    }

    /** Records one use of a coupon, unless the customer has used it up. */
    public boolean tryUse(String customerId, String code) {
        String key = customerId + code;
        int used = uses.getOrDefault(key, 0);
        if (used >= limitPerCustomer) {
            return false;
        }
        uses.put(key, used + 1);
        return true;
    }

    /** The discount, in paise, that a percentage coupon gives. */
    public long discountPaise(long pricePaise, int percent) {
        return pricePaise * (percent / 100);
    }

    public Map<String, Integer> usesSoFar() {
        return uses;
    }
}
// endregion under-review
