package dev.commercepath.java.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.commercepath.java.testing.CouponRules.Coupon;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CouponRulesTest {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    /** 10% off, at most ₹500, on baskets of ₹1,000 or more, from 1 to 30 April 2026. */
    private static final Coupon SAVE10 = new Coupon(
            "SAVE10", 10, 500_00, 1_000_00, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30));

    private static CouponRules at(String instant) {
        return new CouponRules(Clock.fixed(Instant.parse(instant), ZoneId.of("UTC")), INDIA);
    }

    // region amounts
    @Nested
    @DisplayName("during the offer")
    class DuringTheOffer {

        private final CouponRules rules = at("2026-04-15T06:30:00Z");   // noon in India

        @ParameterizedTest(name = "a basket of {0} paise gets {1} paise off")
        @CsvSource({
                "99999,  0",       // one paisa under the minimum
                "100000, 10000",   // exactly the minimum
                "123459, 12345",   // 10% rounds down to a whole paisa
                "500000, 50000",   // exactly the cap
                "900000, 50000",   // over the cap
        })
        void tenPercentWithAMinimumAndACap(long basketPaise, long expectedPaise) {
            assertEquals(expectedPaise, rules.discountPaise(SAVE10, basketPaise));
        }
    }
    // endregion amounts

    // region dates
    @Nested
    @DisplayName("around the dates, in Indian time")
    class AroundTheDates {

        @ParameterizedTest(name = "at {0} the discount is {1}")
        @CsvSource({
                "2026-03-31T18:29:59Z, 0",       // 23:59:59 on 31 March in India
                "2026-03-31T18:30:00Z, 10000",   // midnight, 1 April in India
                "2026-04-30T18:29:59Z, 10000",   // last second of 30 April in India
                "2026-04-30T18:30:00Z, 0",       // 1 May in India
        })
        void validFromTheFirstToTheLastDayInclusive(String instant, long expectedPaise) {
            assertEquals(expectedPaise, at(instant).discountPaise(SAVE10, 100_000));
        }
    }
    // endregion dates

    // region invalid
    @Test
    void aBadCouponIsRejectedWhenItIsCreated() {
        LocalDate april1 = LocalDate.of(2026, 4, 1);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new Coupon("BIG", 101, 0, 0, april1, april1)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new Coupon("ZERO", 0, 0, 0, april1, april1)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new Coupon("BACKWARDS", 10, 0, 0, april1, april1.minusDays(1))),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new Coupon("NEGATIVE", 10, -1, 0, april1, april1)));
    }
    // endregion invalid

    @Test
    void aOneDayCouponWorksOnlyThatDay() {
        Coupon flash = new Coupon("FLASH", 50, 1_000_00, 0, LocalDate.of(2026, 4, 15), LocalDate.of(2026, 4, 15));

        assertThat(at("2026-04-15T06:30:00Z").discountPaise(flash, 2_000)).isEqualTo(1_000);
        assertThat(at("2026-04-16T06:30:00Z").discountPaise(flash, 2_000)).isZero();
    }

    @Test
    void aHundredPercentCouponIsStillCapped() {
        Coupon free = new Coupon("FREE", 100, 300_00, 0, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30));

        assertThat(at("2026-04-15T06:30:00Z").discountPaise(free, 250_00)).isEqualTo(250_00);
        assertThat(at("2026-04-15T06:30:00Z").discountPaise(free, 900_00)).isEqualTo(300_00);
    }
}
