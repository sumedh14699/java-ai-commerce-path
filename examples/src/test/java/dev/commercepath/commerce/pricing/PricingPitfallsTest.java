package dev.commercepath.commerce.pricing;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.pricing.PriceList.Price;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PricingPitfallsTest {

    // region double
    @Test
    void aDoubleCannotHoldMostPrices() {
        double rupees = 19.99;

        assertThat(rupees * 100).isEqualTo(1998.9999999999998);
        // a paisa lost before any discount
        assertThat((long) (rupees * 100)).isEqualTo(1998);
    }
    // endregion double

    // region math-round
    @Test
    void mathRoundRoundsMinusAHalfTowardsZero() {
        // half a paisa owed to the shop rounds up,
        // half a paisa owed back to the customer rounds down
        assertThat(Math.round(2.5)).isEqualTo(3);
        assertThat(Math.round(-2.5)).isEqualTo(-2);
        assertThat(new BigDecimal("-2.5").setScale(0, RoundingMode.HALF_UP)).isEqualByComparingTo("-3");
    }
    // endregion math-round

    // region per-unit
    @Test
    void roundingEachUnitGivesADifferentDiscountFromRoundingTheLine() {
        long unit = 333_33;

        long perUnit = Money.percentOf(unit, 10) * 3;
        long perLine = Money.percentOf(unit * 3, 10);

        assertThat(perUnit).isEqualTo(99_99);
        assertThat(perLine).isEqualTo(100_00);
    }
    // endregion per-unit

    // region rounded-shares
    @Test
    void roundingEachShareLosesAPaisa() {
        long coupon = 100_00;
        // a third, rounded: ₹33.33
        long each = Math.round(coupon / 3.0);

        assertThat(each * 3).isEqualTo(99_99);
        assertThat(Money.split(coupon, List.of(1L, 1L, 1L))).containsExactly(33_34, 33_33, 33_33);
    }
    // endregion rounded-shares

    // region order
    @Test
    void theOrderOfTwoDiscountsChangesTheTotal() {
        long cart = 4_000_00;

        long amountFirst = cart - 500_00 - Money.percentOf(cart - 500_00, 10);
        long percentFirst = cart - Money.percentOf(cart, 10) - 500_00;

        assertThat(amountFirst).isEqualTo(3_150_00);
        assertThat(percentFirst).isEqualTo(3_100_00);
    }
    // endregion order

    // region most-specific
    @Test
    void mostSpecificPriceWinsChargesMembersMoreDuringASale() {
        LocalDate christmas = LocalDate.of(2026, 12, 25);
        List<Price> prices = List.of(
                Price.forDays("TR2-BLK-9", "member", 3_699_00, LocalDate.of(2026, 6, 1), LocalDate.of(2027, 5, 31)),
                Price.forDays("TR2-BLK-9", null, 3_499_00, christmas, christmas));
        var at = christmas.atTime(10, 0).atZone(PriceList.SHOP_ZONE).toInstant();

        // "a member price beats the everyone price" picks the member price
        long mostSpecific = prices.stream().filter(p -> "member".equals(p.group()) && p.inForceAt(at))
                .findFirst().orElseThrow().paise();

        assertThat(mostSpecific).isEqualTo(3_699_00);
        assertThat(new PriceList(prices).priceOf("TR2-BLK-9", Set.of("member"), at)).hasValue(3_499_00);
    }
    // endregion most-specific

    // region utc-day
    @Test
    void aSaleDayInUtcStartsAtHalfPastFiveInIndia() {
        LocalDate christmas = LocalDate.of(2026, 12, 25);
        Price utcDay = new Price("TR2-BLK-9", null, 3_499_00, christmas.atStartOfDay(ZoneOffset.UTC).toInstant(),
                christmas.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());

        var earlyMorningInIndia = LocalDateTime.of(2026, 12, 25, 1, 0).atZone(PriceList.SHOP_ZONE).toInstant();
        var nightAfterInIndia = LocalDateTime.of(2026, 12, 26, 2, 0).atZone(PriceList.SHOP_ZONE).toInstant();

        // shoppers up early miss the sale
        assertThat(utcDay.inForceAt(earlyMorningInIndia)).isFalse();
        // and it runs into the next night
        assertThat(utcDay.inForceAt(nightAfterInIndia)).isTrue();
    }
    // endregion utc-day

    // region grouping
    @Test
    void javasIndianCurrencyFormatGroupsInThousands() {
        String formatted = NumberFormat.getCurrencyInstance(Locale.of("en", "IN")).format(123456.50);

        // not the "1,23,456.50" an Indian reader expects
        assertThat(formatted).endsWith("123,456.50");
        assertThat(Money.rupees(123_456_50)).isEqualTo("₹1,23,456.50");
    }
    // endregion grouping
}
