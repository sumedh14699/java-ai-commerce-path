package dev.commercepath.commerce.orders;

import static dev.commercepath.commerce.orders.OrderMachine.decide;
import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.orders.OrderMachine.Decision;
import dev.commercepath.commerce.orders.OrderMachine.Decision.Ignore;
import dev.commercepath.commerce.orders.OrderMachine.Decision.Move;
import dev.commercepath.commerce.orders.OrderMachine.Decision.Refuse;
import dev.commercepath.commerce.orders.OrderMachine.Decision.Stay;
import dev.commercepath.commerce.orders.OrderMachine.Effect;
import dev.commercepath.commerce.orders.OrderMachine.Event;
import dev.commercepath.commerce.orders.OrderMachine.Order;
import dev.commercepath.commerce.orders.OrderMachine.Status;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OrderMachineTest {

    static final long TOTAL = 3_499_00;

    static Order order(Status status) {
        String payment = status == Status.AWAITING_PAYMENT ? null : "pay_1";
        return new Order("O-1", status, TOTAL, payment, 0);
    }

    // region table
    static final String RULES = """
                      AWAITING  PAID      CONFIRMED SHIPPED   DELIVERED CANCELLED
    new payment       PAID      refund    refund    refund    refund    refund
    payment failed    ignore    ignore    ignore    ignore    ignore    ignore
    window closed     CANCELLED ignore    ignore    ignore    ignore    ignore
    cancel            CANCELLED CANCELLED CANCELLED refuse    refuse    ignore
    stock confirmed   refuse    CONFIRMED ignore    ignore    ignore    return
    stock lost        refuse    CANCELLED refuse    refuse    refuse    ignore
    shipped           refuse    refuse    SHIPPED   ignore    ignore    refuse
    delivered         refuse    refuse    refuse    DELIVERED ignore    refuse
    """;

    static final List<Map.Entry<String, Event>> EVENTS = List.of(
            Map.entry("new payment", new Event.PaymentSucceeded("pay_2", TOTAL)),
            Map.entry("payment failed", new Event.PaymentFailed("pay_0")),
            Map.entry("window closed", new Event.PaymentWindowClosed()),
            Map.entry("cancel", new Event.CancelRequested("shopper")),
            Map.entry("stock confirmed", new Event.StockConfirmed()),
            Map.entry("stock lost", new Event.StockLost()),
            Map.entry("shipped", new Event.Shipped("AWB-1")),
            Map.entry("delivered", new Event.Delivered()));

    @Test
    void everyEventInEveryStatusHasARule() {
        StringBuilder table = new StringBuilder(" ".repeat(18));
        for (Status status : Status.values()) {
            table.append(cell(status == Status.AWAITING_PAYMENT ? "AWAITING" : status.name()));
        }
        table = new StringBuilder(table.toString().stripTrailing()).append('\n');
        for (Map.Entry<String, Event> event : EVENTS) {
            StringBuilder line = new StringBuilder("%-18s".formatted(event.getKey()));
            for (Status status : Status.values()) {
                line.append(cell(name(decide(order(status), event.getValue()))));
            }
            table.append(line.toString().stripTrailing()).append('\n');
        }
        assertThat(table.toString()).isEqualTo(RULES);
    }

    /** A move shows the new status in capitals; anything else is lower case. */
    static String name(Decision decision) {
        return switch (decision) {
            case Move move -> move.to().name();
            case Stay stay -> stay.effects().getFirst() instanceof Effect.Refund ? "refund" : "return";
            case Ignore ignore -> "ignore";
            case Refuse refuse -> "refuse";
        };
    }
    // endregion table

    static String cell(String text) {
        return "%-10s".formatted(text);
    }

    // region effects
    @Test
    void cancellingUndoesWhatWasDoneSoFar() {
        assertThat(decide(order(Status.AWAITING_PAYMENT), new Event.CancelRequested("shopper")))
                .isEqualTo(new Move(Status.CANCELLED, List.of(new Effect.ReleaseStock())));
        // the stock has not answered; if it says "confirmed", it goes back then
        assertThat(decide(order(Status.PAID), new Event.CancelRequested("shopper")))
                .isEqualTo(new Move(Status.CANCELLED, List.of(new Effect.Refund("pay_1", TOTAL))));
        assertThat(decide(order(Status.CONFIRMED), new Event.CancelRequested("shopper")))
                .isEqualTo(new Move(Status.CANCELLED,
                        List.of(new Effect.ReturnStockToShelf(), new Effect.Refund("pay_1", TOTAL))));
    }

    @Test
    void onlyWhatIsLeftIsRefunded() {
        Order partly = new Order("O-1", Status.CONFIRMED, TOTAL, "pay_1", 500_00);
        Order fully = new Order("O-1", Status.CONFIRMED, TOTAL, "pay_1", TOTAL);

        assertThat(decide(partly, new Event.CancelRequested("shop"))).isEqualTo(new Move(Status.CANCELLED,
                List.of(new Effect.ReturnStockToShelf(), new Effect.Refund("pay_1", 2_999_00))));
        // nothing left: no refund of ₹0
        assertThat(decide(fully, new Event.CancelRequested("shop")))
                .isEqualTo(new Move(Status.CANCELLED, List.of(new Effect.ReturnStockToShelf())));
    }
    // endregion effects

    // region payments
    @Test
    void theOrdersOwnPaymentReportedAgainIsIgnored() {
        assertThat(decide(order(Status.SHIPPED), new Event.PaymentSucceeded("pay_1", TOTAL)))
                .isInstanceOf(Ignore.class);
    }

    @Test
    void aPaymentOfTheWrongAmountIsGivenBackAndTheOrderWaits() {
        assertThat(decide(order(Status.AWAITING_PAYMENT), new Event.PaymentSucceeded("pay_1", 3_000_00)))
                .isEqualTo(new Stay(List.of(new Effect.Refund("pay_1", 3_000_00))));
    }

    @Test
    void stockLostAfterPaymentCancelsAndRefunds() {
        assertThat(decide(order(Status.PAID), new Event.StockLost()))
                .isEqualTo(new Move(Status.CANCELLED, List.of(new Effect.Refund("pay_1", TOTAL))));
    }
    // endregion payments
}
