package dev.commercepath.java.modern;

import dev.commercepath.java.modern.PaymentMethod.CashOnDelivery;
import dev.commercepath.java.modern.PaymentMethod.Card;
import dev.commercepath.java.modern.PaymentMethod.NetBanking;
import dev.commercepath.java.modern.PaymentMethod.Network;
import dev.commercepath.java.modern.PaymentMethod.Upi;

/**
 * Checkout rules for each payment method. The fees and the cash limit are made-up example
 * values, not real ones. Amounts are whole paise in a {@code long} (₹1 = 100 paise).
 */
public final class PaymentRules {

    /** Cash on delivery is refused for orders above ₹10,000. */
    public static final long CASH_LIMIT_PAISE = 10_000_00L;

    private PaymentRules() {}

    // region decision
    /** The result of a check: approved with a fee, or declined with a reason. Nothing else. */
    public sealed interface Decision {
        record Approved(long feePaise) implements Decision {}

        record Declined(String reason) implements Decision {}
    }
    // endregion decision

    // region check
    public static Decision check(PaymentMethod method, long totalPaise) {
        if (totalPaise < 0) {
            throw new IllegalArgumentException("total must not be negative");
        }
        return switch (method) {
            case null -> new Decision.Declined("Choose a payment method.");
            case Card card when card.network() == Network.AMEX ->
                    new Decision.Approved(basisPoints(totalPaise, 250));   // 2.5%
            case Card card -> new Decision.Approved(basisPoints(totalPaise, 180));   // 1.8%
            case Upi upi -> new Decision.Approved(0);
            case NetBanking bank -> new Decision.Approved(15_00);          // ₹15
            case CashOnDelivery cash when totalPaise > CASH_LIMIT_PAISE ->
                    new Decision.Declined("Cash on delivery is only for orders up to ₹10,000.");
            case CashOnDelivery cash -> new Decision.Approved(40_00);      // ₹40 handling
        };
    }
    // endregion check

    // region label
    /** The line printed on the receipt. A record pattern takes the components out by position. */
    public static String receiptLabel(PaymentMethod method) {
        return switch (method) {
            case Card(Network network, String last4) -> network + " card ending " + last4;
            case Upi(String address) -> "UPI " + address;
            case NetBanking(String bank) -> "Net banking, " + bank;
            case CashOnDelivery() -> "Cash on delivery";
        };
    }
    // endregion label

    /** A share of the total in hundredths of a percent, rounded down to whole paise. */
    static long basisPoints(long totalPaise, int points) {
        return Math.multiplyExact(totalPaise, points) / 10_000;
    }
}
