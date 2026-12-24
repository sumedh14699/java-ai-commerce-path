package dev.commercepath.java.testing;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** How much a percentage coupon takes off a basket. Amounts are whole paise. */
public final class CouponRules {

    /** A coupon such as "10% off, at most ₹500, on baskets of ₹1,000 or more, during April". */
    public record Coupon(
            String code, int percentOff, long maxDiscountPaise, long minBasketPaise,
            LocalDate validFrom, LocalDate validUntil) {

        public Coupon {
            Objects.requireNonNull(code, "code");
            if (percentOff < 1 || percentOff > 100) {
                throw new IllegalArgumentException("percentOff must be 1 to 100, was " + percentOff);
            }
            if (maxDiscountPaise < 0 || minBasketPaise < 0) {
                throw new IllegalArgumentException("amounts must not be negative");
            }
            if (validUntil.isBefore(validFrom)) {
                throw new IllegalArgumentException("validUntil is before validFrom");
            }
        }
    }

    // region rules
    private final Clock clock;
    private final ZoneId zone;

    /** The clock is passed in, so a test can fix the time. The zone decides which calendar day it is. */
    public CouponRules(Clock clock, ZoneId zone) {
        this.clock = clock;
        this.zone = zone;
    }

    public long discountPaise(Coupon coupon, long basketPaise) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        if (today.isBefore(coupon.validFrom()) || today.isAfter(coupon.validUntil())) {
            return 0;
        }
        if (basketPaise < coupon.minBasketPaise()) {
            return 0;
        }
        long discount = Math.multiplyExact(basketPaise, coupon.percentOff()) / 100;   // rounds down
        return Math.min(discount, coupon.maxDiscountPaise());
    }
    // endregion rules
}
