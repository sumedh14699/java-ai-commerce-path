package dev.commercepath.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.orders.OrderBook.RefundAnswer;
import dev.commercepath.commerce.orders.OrderMachine.Decision;
import dev.commercepath.commerce.orders.OrderMachine.Event;
import dev.commercepath.commerce.orders.OrderMachine.Status;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class OrderBookTest {

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final long TOTAL = 3_499_00;

    final OrderBook book = OrdersDb.emptyBook();

    void paid(String ref) {
        book.place(ref, TOTAL);
        book.handle(ref, new Event.PaymentSucceeded("pay-" + ref, TOTAL), NOON);
    }

    // region history
    @Test
    void changesAndRefusalsAreKeptRepeatsAreNot() {
        paid("O-1");
        book.handle("O-1", new Event.PaymentSucceeded("pay-O-1", TOTAL), NOON.plusSeconds(5));
        // the warehouse tries to ship before the stock is confirmed
        Decision early = book.handle("O-1", new Event.Shipped("AWB-1"), NOON.plusSeconds(9));

        assertThat(early).isInstanceOf(Decision.Refuse.class);
        assertThat(OrdersDb.jdbc().queryForList("""
                SELECT from_status || ' -> ' || to_status || coalesce(': ' || note, '')
                FROM order_history ORDER BY id""", String.class))
                .containsExactly("AWAITING_PAYMENT -> PAID",
                        "PAID -> PAID: cannot ship an order that is PAID");
        assertThat(OrdersDb.effects("O-1")).containsExactly("CONFIRM_STOCK");
    }
    // endregion history

    // region stray-twice
    @Test
    void aStrayPaymentReportedTwiceIsRefundedOnce() {
        paid("O-1");

        book.handle("O-1", new Event.PaymentSucceeded("pay-2", TOTAL), NOON);
        Decision again = book.handle("O-1", new Event.PaymentSucceeded("pay-2", TOTAL), NOON);

        assertThat(again).isInstanceOf(Decision.Ignore.class);
        assertThat(OrdersDb.effects("O-1")).containsExactly("CONFIRM_STOCK", "REFUND pay-2 349900");
        // a refund of someone else's payment does not count against this order's
        assertThat(book.find("O-1").refundedPaise()).isZero();
    }
    // endregion stray-twice

    // region partial-refunds
    @Test
    void partialRefundsAnswerEveryCase() {
        paid("O-1");
        paid("O-2");
        book.place("O-3", TOTAL);

        assertThat(book.refund("O-1", "return-1", 2_000_00)).isEqualTo(new RefundAnswer.Refunded(2_000_00));
        assertThat(book.refund("O-1", "return-1", 2_000_00))
                .isEqualTo(new RefundAnswer.AlreadyRefunded(2_000_00));
        assertThat(book.refund("O-1", "return-1", 1_000_00)).isEqualTo(new RefundAnswer.KeyClash(2_000_00));
        assertThat(book.refund("O-1", "goodwill-1", 1_500_00)).isEqualTo(new RefundAnswer.TooMuch(1_499_00));
        // keys belong to one order
        assertThat(book.refund("O-2", "return-1", 2_000_00)).isEqualTo(new RefundAnswer.Refunded(2_000_00));
        // not paid, so nothing to refund
        assertThat(book.refund("O-3", "return-1", 1_00)).isEqualTo(new RefundAnswer.TooMuch(0));
    }

    @Test
    void cancellingAfterPartialRefundsRefundsOnlyTheRest() {
        paid("O-1");
        book.refund("O-1", "goodwill-1", 500_00);

        book.handle("O-1", new Event.CancelRequested("shopper"), NOON.plusSeconds(60));

        assertThat(book.find("O-1").status()).isEqualTo(Status.CANCELLED);
        assertThat(book.find("O-1").refundedPaise()).isEqualTo(TOTAL);
        assertThat(OrdersDb.effects("O-1"))
                .containsExactly("CONFIRM_STOCK", "REFUND pay-O-1 50000", "REFUND pay-O-1 299900");
    }
    // endregion partial-refunds
}
