package dev.commercepath.commerce.pricing;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.pricing.CartPricer.Coupon;
import dev.commercepath.commerce.pricing.CartPricer.Line;
import dev.commercepath.commerce.pricing.CartPricer.PricedCart;
import dev.commercepath.commerce.pricing.CartPricer.PricedLine;
import dev.commercepath.commerce.pricing.CartPricer.Sale;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CartPricerTest {

    static final Line SHOES = new Line("TR2-BLK-9", 1, 3_499_00, Set.of("running shoes"));
    static final Line BOTTLES = new Line("BOT1-RED", 2, 799_00, Set.of("water bottles"));
    static final Sale SHOE_SALE = new Sale("Running shoe sale", "running shoes", 10);
    static final Coupon SAVE500 = new Coupon.AmountOff("SAVE500", 500_00, 3_000_00, false);

    @Test
    void noDiscountsIsUnitPriceTimesQuantity() {
        PricedCart cart = CartPricer.price(List.of(SHOES, BOTTLES), List.of(), Optional.empty());

        assertThat(cart.totalPaise()).isEqualTo(5_097_00);
        assertThat(cart.notes()).isEmpty();
    }

    // region sale-then-coupon
    @Test
    void aSaleThenACouponSharedAcrossTheLines() {
        PricedCart cart = CartPricer.price(List.of(SHOES, BOTTLES), List.of(SHOE_SALE), Optional.of(SAVE500));

        // shoes 3,499.00 less 349.90 = 3,149.10, and bottles 1,598.00:
        // the coupon is shared 3,149.10 : 1,598.00
        assertThat(cart.lines()).containsExactly(
                new PricedLine("TR2-BLK-9", 1, 3_499_00, 349_90, 331_69),
                new PricedLine("BOT1-RED", 2, 1_598_00, 0, 168_31));
        assertThat(cart.totalPaise()).isEqualTo(4_247_10);
        assertThat(cart.notes()).containsExactly(
                "Running shoe sale: 10% off TR2-BLK-9, -₹349.90",
                "Coupon SAVE500: -₹500.00");
    }
    // endregion sale-then-coupon

    @Test
    void theLinesAlwaysAddUpToTheTotal() {
        PricedCart cart = CartPricer.price(List.of(SHOES, BOTTLES, new Line("SOCK-M", 3, 333_33, Set.of())),
                List.of(SHOE_SALE), Optional.of(new Coupon.PercentOff("TEN", 10, 1_000_00, 0, false)));

        assertThat(cart.lines().stream().mapToLong(PricedLine::netPaise).sum()).isEqualTo(cart.totalPaise());
        long couponTotal = cart.lines().stream().mapToLong(PricedLine::couponPaise).sum();
        // 10% of 3,149.10 + 1,598.00 + 999.99 = 574.709, rounded once
        assertThat(couponTotal).isEqualTo(574_71);
    }

    @Test
    void salesAreNotStacked() {
        Sale everything = new Sale("Winter sale", "running shoes", 20);

        PricedCart cart = CartPricer.price(List.of(SHOES), List.of(SHOE_SALE, everything), Optional.empty());

        // 20%, not 30% or 28%
        assertThat(cart.lines().getFirst().salePaise()).isEqualTo(699_80);
    }

    @Test
    void aCouponCanLeaveOutLinesAlreadyOnSale() {
        Coupon fullPriceOnly = new Coupon.AmountOff("FULL200", 200_00, 0, true);

        PricedCart cart = CartPricer.price(List.of(SHOES, BOTTLES), List.of(SHOE_SALE), Optional.of(fullPriceOnly));

        assertThat(cart.lines()).extracting(PricedLine::couponPaise).containsExactly(0L, 200_00L);
    }

    @Test
    void aCouponThatCoversNothingSaysSo() {
        Coupon fullPriceOnly = new Coupon.AmountOff("FULL200", 200_00, 0, true);

        PricedCart cart = CartPricer.price(List.of(SHOES), List.of(SHOE_SALE), Optional.of(fullPriceOnly));

        assertThat(cart.lines().getFirst().couponPaise()).isZero();
        assertThat(cart.notes()).contains("Coupon FULL200 covers nothing in this cart");
    }

    // region minimum
    @Test
    void theMinimumIsCheckedAfterTheSales() {
        Line pricierShoes = new Line("RD5-NVY-9", 1, 3_100_00, Set.of("running shoes"));

        PricedCart cart = CartPricer.price(List.of(pricierShoes), List.of(SHOE_SALE), Optional.of(SAVE500));

        assertThat(cart.totalPaise()).isEqualTo(2_790_00);
        assertThat(cart.notes()).contains("Coupon SAVE500 needs ₹3,000.00 of items it covers; this cart has ₹2,790.00");
    }
    // endregion minimum

    @Test
    void aCouponNeverTakesALineBelowZero() {
        Coupon huge = new Coupon.AmountOff("HUGE", 10_000_00, 0, false);

        PricedCart cart = CartPricer.price(List.of(BOTTLES), List.of(), Optional.of(huge));

        assertThat(cart.totalPaise()).isZero();
        assertThat(cart.lines().getFirst().couponPaise()).isEqualTo(1_598_00);
    }

    @Test
    void aPercentCouponStopsAtItsCap() {
        Coupon tenUpTo300 = new Coupon.PercentOff("TEN", 10, 300_00, 0, false);

        PricedCart cart = CartPricer.price(List.of(SHOES, BOTTLES), List.of(), Optional.of(tenUpTo300));

        // 10% would be 509.70
        assertThat(cart.totalPaise()).isEqualTo(5_097_00 - 300_00);
    }

    @Test
    void anEmptyCartCostsNothing() {
        assertThat(CartPricer.price(List.of(), List.of(SHOE_SALE), Optional.of(SAVE500)).totalPaise()).isZero();
    }
}
