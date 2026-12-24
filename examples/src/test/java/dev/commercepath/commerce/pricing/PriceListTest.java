package dev.commercepath.commerce.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.pricing.PriceList.Price;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PriceListTest {

    static final LocalDate CHRISTMAS = LocalDate.of(2026, 12, 25);

    static Instant india(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(PriceList.SHOP_ZONE).toInstant();
    }

    // region fixture
    final PriceList prices = new PriceList(List.of(
            new Price("TR2-BLK-9", null, 3_999_00, india("2026-01-01T00:00"), null),
            new Price("TR2-BLK-9", "member", 3_699_00, india("2026-06-01T00:00"), null),
            Price.forDays("TR2-BLK-9", null, 3_499_00, CHRISTMAS, CHRISTMAS.plusDays(1))));
    // endregion fixture

    @Test
    void theRegularPriceWhenNothingElseApplies() {
        assertThat(prices.priceOf("TR2-BLK-9", Set.of(), india("2026-12-24T23:59:59"))).hasValue(3_999_00);
    }

    // region calendar
    @Test
    void aSaleRunsOnTheShopsCalendarWithTheLastDayIncluded() {
        assertThat(prices.priceOf("TR2-BLK-9", Set.of(), india("2026-12-25T00:00"))).hasValue(3_499_00);
        assertThat(prices.priceOf("TR2-BLK-9", Set.of(), india("2026-12-26T23:59:59"))).hasValue(3_499_00);
        assertThat(prices.priceOf("TR2-BLK-9", Set.of(), india("2026-12-27T00:00"))).hasValue(3_999_00);
    }
    // endregion calendar

    @Test
    void aGroupPriceOnlyForThatGroup() {
        assertThat(prices.priceOf("TR2-BLK-9", Set.of("member"), india("2026-07-01T12:00"))).hasValue(3_699_00);
        assertThat(prices.priceOf("TR2-BLK-9", Set.of("staff"), india("2026-07-01T12:00"))).hasValue(3_999_00);
    }

    // region lowest
    @Test
    void aMemberGetsTheSalePriceWhenItIsLower() {
        assertThat(prices.priceOf("TR2-BLK-9", Set.of("member"), india("2026-12-25T10:00"))).hasValue(3_499_00);
    }
    // endregion lowest

    @Test
    void noPriceIsNotZero() {
        assertThat(prices.priceOf("RD5-NVY-9", Set.of(), india("2026-12-25T10:00"))).isEmpty();
        assertThat(prices.priceOf("TR2-BLK-9", Set.of(), india("2025-12-31T23:59"))).isEmpty();
    }

    @Test
    void aPriceMustBeRealAndLastSomeTime() {
        assertThatThrownBy(() -> new Price("X", null, 0, india("2026-01-01T00:00"), null))
                .hasMessage("X: a price must be more than zero, not 0");
        assertThatThrownBy(() -> new Price("X", null, 100, india("2026-01-02T00:00"), india("2026-01-01T00:00")))
                .hasMessage("X: a price must end after it starts");
    }
}
