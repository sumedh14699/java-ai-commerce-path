package dev.commercepath.java.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.commercepath.java.testing.CouponRules.Coupon;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.MockitoSession;
import org.mockito.exceptions.misusing.InvalidUseOfMatchersException;
import org.mockito.exceptions.misusing.PotentialStubbingProblem;
import org.mockito.exceptions.misusing.UnnecessaryStubbingException;
import org.mockito.quality.Strictness;

/** Each test shows a testing mistake from the lesson, and what it does. */
class TestingPitfallsTest {

    interface Catalogue {
        boolean inStock(String sku, int quantity);

        String name(String sku);

        List<String> related(String sku);

        Optional<String> brand(String sku);

        long pricePaise(String sku);
    }

    // region time-zone
    @Test
    void theSameInstantIsADifferentDayInIndiaAndInUtc() {
        Coupon april = new Coupon("APRIL", 10, 500_00, 0, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30));
        Clock clock = Clock.fixed(Instant.parse("2026-03-31T19:00:00Z"), ZoneOffset.UTC);   // 00:30, 1 April, in India

        long inUtc = new CouponRules(clock, ZoneOffset.UTC).discountPaise(april, 1_000_00);
        long inIndia = new CouponRules(clock, ZoneId.of("Asia/Kolkata")).discountPaise(april, 1_000_00);

        assertThat(inUtc).isZero();            // still 31 March in UTC: the shopper is told the coupon is not valid
        assertThat(inIndia).isEqualTo(100_00);
    }
    // endregion time-zone

    // region unused-stub
    @Test
    void strictStubsFailATestThatStubsSomethingItNeverUses() {
        MockitoSession session = Mockito.mockitoSession().strictness(Strictness.STRICT_STUBS).startMocking();
        Catalogue catalogue = mock(Catalogue.class);
        when(catalogue.inStock("RUN-9", 1)).thenReturn(true);   // the code under test never asks

        assertThatThrownBy(session::finishMocking).isInstanceOf(UnnecessaryStubbingException.class);
    }
    // endregion unused-stub

    // region mismatch
    @Test
    void strictStubsFailFastWhenTheCodeCallsWithOtherArguments() {
        MockitoSession session = Mockito.mockitoSession().strictness(Strictness.STRICT_STUBS).startMocking();
        Checkout.Stock stock = mock(Checkout.Stock.class);
        when(stock.reserve("RUN-9", 2)).thenReturn(true);   // the test author expected two pairs
        Checkout checkout = new Checkout(mock(Checkout.Prices.class), stock, mock(Checkout.Orders.class));

        // Checkout asks for one pair. A lenient mock would answer false, and the test would see OutOfStock.
        Throwable problem = catchThrowable(() -> checkout.place("k", "c-7", List.of(new Checkout.Line("RUN-9", 1))));
        session.finishMocking(problem);   // the test has already failed, so skip the unused-stub check

        assertThat(problem).isInstanceOf(PotentialStubbingProblem.class);
    }
    // endregion mismatch

    // region any-primitive
    @Test
    void anyForAPrimitiveParameterThrowsNullPointerException() {
        Catalogue catalogue = mock(Catalogue.class);

        // any() returns null, and Java cannot unbox null into the int parameter.
        assertThatThrownBy(() -> when(catalogue.inStock(anyString(), any())).thenReturn(true))
                .isInstanceOf(NullPointerException.class);
        // The two matchers are still recorded, and Mockito reports them at its next check.
        assertThatThrownBy(Mockito::validateMockitoUsage).isInstanceOf(InvalidUseOfMatchersException.class);

        when(catalogue.inStock(anyString(), anyInt())).thenReturn(true);   // the matcher for an int
        assertThat(catalogue.inStock("RUN-9", 5)).isTrue();
    }
    // endregion any-primitive

    // region defaults
    @Test
    void anUnstubbedMockReturnsEmptyValuesInsteadOfFailing() {
        Catalogue catalogue = mock(Catalogue.class);

        assertThat(catalogue.inStock("RUN-9", 1)).isFalse();
        assertThat(catalogue.pricePaise("RUN-9")).isZero();
        assertThat(catalogue.name("RUN-9")).isNull();
        assertThat(catalogue.related("RUN-9")).isEmpty();
        assertThat(catalogue.brand("RUN-9")).isEmpty();
        // A test that forgot a stub gets these, and may pass for the wrong reason.
    }
    // endregion defaults
}
