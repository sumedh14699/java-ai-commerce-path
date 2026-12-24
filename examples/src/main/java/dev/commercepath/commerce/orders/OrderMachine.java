package dev.commercepath.commerce.orders;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The rules for one order, as a pure function: given the order as it stands and
 * something that happened, decide what the order becomes and what other systems must
 * do. Nothing here talks to a database or a payment provider, so every rule can be
 * tested without either.
 */
public final class OrderMachine {

    private OrderMachine() {}

    // region model
    public enum Status { AWAITING_PAYMENT, PAID, CONFIRMED, SHIPPED, DELIVERED, CANCELLED }

    /** The order as the rules see it. paymentRef is set once paid. */
    public record Order(String ref, Status status, long totalPaise, String paymentRef, long refundedPaise) {
        public Order {
            Objects.requireNonNull(ref);
            Objects.requireNonNull(status);
        }
    }

    /** Reported by the shopper, the provider, the stock or the courier. */
    public sealed interface Event {
        /** The provider has captured the money: it is now the shop's. */
        record PaymentSucceeded(String paymentRef, long amountPaise) implements Event {}
        record PaymentFailed(String paymentRef) implements Event {}
        /** The checkout's time ran out with no payment. */
        record PaymentWindowClosed() implements Event {}
        record CancelRequested(String by) implements Event {}
        record StockConfirmed() implements Event {}
        record StockLost() implements Event {}
        record Shipped(String trackingRef) implements Event {}
        record Delivered() implements Event {}
    }

    /** Work for other systems, done after the change is saved. */
    public sealed interface Effect {
        record ConfirmStock() implements Effect {}
        record ReleaseStock() implements Effect {}
        record ReturnStockToShelf() implements Effect {}
        record Refund(String paymentRef, long amountPaise) implements Effect {}
    }

    public sealed interface Decision {
        /** The order changes status, and these effects follow. */
        record Move(Status to, List<Effect> effects) implements Decision {}

        /** The status stays, but something must still be done. */
        record Stay(List<Effect> effects) implements Decision {}

        /** Nothing to do: the event was seen before, or no longer matters. */
        record Ignore(String why) implements Decision {}

        /** The event makes no sense now. Kept in the history for a person. */
        record Refuse(String why) implements Decision {}
    }
    // endregion model

    // region decide
    public static Decision decide(Order order, Event event) {
        Status status = order.status();
        return switch (event) {
            case Event.PaymentSucceeded paid when paid.paymentRef().equals(order.paymentRef()) ->
                    new Decision.Ignore("payment " + paid.paymentRef() + " is already recorded");
            case Event.PaymentSucceeded paid when status == Status.AWAITING_PAYMENT
                    && paid.amountPaise() == order.totalPaise() ->
                    new Decision.Move(Status.PAID, List.of(new Effect.ConfirmStock()));
            // the wrong amount, a second payment, or one after a cancel
            case Event.PaymentSucceeded paid -> new Decision.Stay(
                    List.of(new Effect.Refund(paid.paymentRef(), paid.amountPaise())));

            // one attempt failed; the shopper can still try again
            case Event.PaymentFailed failed -> new Decision.Ignore("a failed attempt changes nothing");

            case Event.PaymentWindowClosed closed when status == Status.AWAITING_PAYMENT ->
                    new Decision.Move(Status.CANCELLED, List.of(new Effect.ReleaseStock()));
            case Event.PaymentWindowClosed closed -> new Decision.Ignore("order is " + status);

            case Event.CancelRequested cancel -> switch (status) {
                case AWAITING_PAYMENT ->
                        new Decision.Move(Status.CANCELLED, List.of(new Effect.ReleaseStock()));
                // the stock's answer is still to come: StockConfirmed puts it back
                case PAID -> new Decision.Move(Status.CANCELLED, refundTheRest(order));
                case CONFIRMED -> new Decision.Move(Status.CANCELLED,
                        with(new Effect.ReturnStockToShelf(), refundTheRest(order)));
                case SHIPPED, DELIVERED ->
                        new Decision.Refuse("order is " + status + ": start a return instead");
                case CANCELLED -> new Decision.Ignore("order is already cancelled");
            };

            case Event.StockConfirmed confirmed -> switch (status) {
                case PAID -> new Decision.Move(Status.CONFIRMED, List.of());
                case CONFIRMED, SHIPPED, DELIVERED -> new Decision.Ignore("stock already confirmed");
                case CANCELLED -> new Decision.Stay(List.of(new Effect.ReturnStockToShelf()));
                case AWAITING_PAYMENT -> new Decision.Refuse("stock confirmed before payment");
            };

            // the hold ran out before the payment arrived: undo the payment step
            case Event.StockLost lost -> switch (status) {
                case PAID -> new Decision.Move(Status.CANCELLED, refundTheRest(order));
                case CANCELLED -> new Decision.Ignore("order is already cancelled");
                case AWAITING_PAYMENT, CONFIRMED, SHIPPED, DELIVERED ->
                        new Decision.Refuse("stock lost while order is " + status);
            };

            case Event.Shipped shipped -> switch (status) {
                case CONFIRMED -> new Decision.Move(Status.SHIPPED, List.of());
                case SHIPPED, DELIVERED -> new Decision.Ignore("already shipped");
                case AWAITING_PAYMENT, PAID, CANCELLED ->
                        new Decision.Refuse("cannot ship an order that is " + status);
            };

            case Event.Delivered delivered -> switch (status) {
                case SHIPPED -> new Decision.Move(Status.DELIVERED, List.of());
                case DELIVERED -> new Decision.Ignore("already delivered");
                case AWAITING_PAYMENT, PAID, CONFIRMED, CANCELLED ->
                        new Decision.Refuse("cannot deliver an order that is " + status);
            };
        };
    }

    /** Whatever part of the payment has not been refunded yet, if any. */
    private static List<Effect> refundTheRest(Order order) {
        long rest = order.totalPaise() - order.refundedPaise();
        return rest > 0 ? List.of(new Effect.Refund(order.paymentRef(), rest)) : List.of();
    }

    private static List<Effect> with(Effect first, List<Effect> rest) {
        List<Effect> all = new ArrayList<>(List.of(first));
        all.addAll(rest);
        return List.copyOf(all);
    }
    // endregion decide
}
