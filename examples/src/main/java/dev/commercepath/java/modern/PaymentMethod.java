package dev.commercepath.java.modern;

import java.util.Objects;

// region payment-method
/**
 * How a shopper pays. The interface is sealed and its records sit in the same file, so the
 * compiler knows these four are the only kinds of payment method there are.
 */
public sealed interface PaymentMethod {

    /** A saved card. Only the last four digits are kept. */
    record Card(Network network, String last4) implements PaymentMethod {
        public Card {
            Objects.requireNonNull(network, "network");
            if (last4 == null || !last4.matches("[0-9]{4}")) {
                throw new IllegalArgumentException("last4 must be four digits");
            }
        }
    }

    /** A UPI payment to an address such as shop@okbank. */
    record Upi(String address) implements PaymentMethod {
        public Upi {
            if (address == null || !address.matches("[A-Za-z0-9._-]+@[A-Za-z0-9]+")) {
                throw new IllegalArgumentException("UPI address must look like name@bank");
            }
        }
    }

    /** Net banking through a bank's own page. */
    record NetBanking(String bank) implements PaymentMethod {
        public NetBanking {
            if (bank == null || bank.isBlank()) {
                throw new IllegalArgumentException("bank must not be blank");
            }
        }
    }

    /** Cash to the courier. It carries no data, but it is still a type of its own. */
    record CashOnDelivery() implements PaymentMethod {}

    enum Network { VISA, MASTERCARD, RUPAY, AMEX }
}
// endregion payment-method
