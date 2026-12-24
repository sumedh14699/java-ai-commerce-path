package dev.commercepath.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.orders.OrderMachine.Event;
import dev.commercepath.commerce.orders.OrderMachine.Status;
import org.junit.jupiter.api.Test;

/** Mistakes in how an order's state is modelled. No database needed. */
class OrderRulesPitfallsTest {

    static final long TOTAL = OrderMachineTest.TOTAL;

    // region flags
    record FlaggedOrder(boolean paid, boolean shipped, boolean cancelled) {

        /** A cancel handler that only sets its own flag. */
        FlaggedOrder cancel() {
            return new FlaggedOrder(paid, shipped, true);
        }
    }

    @Test
    void flagsCanDescribeAnOrderThatIsShippedAndCancelled() {
        FlaggedOrder order = new FlaggedOrder(true, true, false).cancel();

        // the parcel is on its way and the refund is too: the shopper gets both
        assertThat(order.shipped() && order.cancelled()).isTrue();
    }
    // endregion flags

    // region latest-event
    /** The status follows whichever payment event arrived last. */
    static Status fromLatestEvent(Status current, Event event) {
        return switch (event) {
            case Event.PaymentSucceeded paid -> Status.PAID;
            case Event.PaymentFailed failed -> Status.CANCELLED;
            default -> current;
        };
    }

    @Test
    void aLateFailureCancelsAPaidOrder() {
        Status status = Status.AWAITING_PAYMENT;
        // the second attempt succeeded; the first one's failure arrives later
        status = fromLatestEvent(status, new Event.PaymentSucceeded("pay_2", TOTAL));
        status = fromLatestEvent(status, new Event.PaymentFailed("pay_1"));

        // the shopper has paid, the order is cancelled, and nothing refunds them
        assertThat(status).isEqualTo(Status.CANCELLED);
    }
    // endregion latest-event
}
