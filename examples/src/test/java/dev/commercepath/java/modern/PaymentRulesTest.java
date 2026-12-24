package dev.commercepath.java.modern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.java.modern.PaymentMethod.CashOnDelivery;
import dev.commercepath.java.modern.PaymentMethod.Card;
import dev.commercepath.java.modern.PaymentMethod.NetBanking;
import dev.commercepath.java.modern.PaymentMethod.Network;
import dev.commercepath.java.modern.PaymentMethod.Upi;
import dev.commercepath.java.modern.PaymentRules.Decision.Approved;
import dev.commercepath.java.modern.PaymentRules.Decision.Declined;
import org.junit.jupiter.api.Test;

class PaymentRulesTest {

    @Test
    void chargesEachMethodItsOwnFee() {
        long total = 2_000_00;   // ₹2,000
        assertThat(PaymentRules.check(new Card(Network.VISA, "4242"), total)).isEqualTo(new Approved(36_00));
        assertThat(PaymentRules.check(new Card(Network.AMEX, "0005"), total)).isEqualTo(new Approved(50_00));
        assertThat(PaymentRules.check(new Upi("shop@okbank"), total)).isEqualTo(new Approved(0));
        assertThat(PaymentRules.check(new NetBanking("SBI"), total)).isEqualTo(new Approved(15_00));
        assertThat(PaymentRules.check(new CashOnDelivery(), total)).isEqualTo(new Approved(40_00));
    }

    @Test
    void limitsCashOnDeliveryAtTheBoundary() {
        assertThat(PaymentRules.check(new CashOnDelivery(), PaymentRules.CASH_LIMIT_PAISE))
                .isEqualTo(new Approved(40_00));
        assertThat(PaymentRules.check(new CashOnDelivery(), PaymentRules.CASH_LIMIT_PAISE + 1))
                .isInstanceOf(Declined.class);
    }

    @Test
    void handlesZeroNullAndBadTotals() {
        assertThat(PaymentRules.check(new Card(Network.RUPAY, "1111"), 0)).isEqualTo(new Approved(0));
        assertThat(PaymentRules.check(new Card(Network.RUPAY, "1111"), 55)).isEqualTo(new Approved(0));   // rounds down
        assertThat(PaymentRules.check(null, 100)).isEqualTo(new Declined("Choose a payment method."));
        assertThatIllegalArgumentException().isThrownBy(() -> PaymentRules.check(new Upi("a@b"), -1));
        assertThatThrownBy(() -> PaymentRules.check(new Card(Network.VISA, "4242"), Long.MAX_VALUE / 100))
                .isInstanceOf(ArithmeticException.class);   // the fee calculation would overflow
    }

    @Test
    void labelsEveryMethodForTheReceipt() {
        assertThat(PaymentRules.receiptLabel(new Card(Network.MASTERCARD, "4444"))).isEqualTo("MASTERCARD card ending 4444");
        assertThat(PaymentRules.receiptLabel(new Upi("shop@okbank"))).isEqualTo("UPI shop@okbank");
        assertThat(PaymentRules.receiptLabel(new NetBanking("HDFC"))).isEqualTo("Net banking, HDFC");
        assertThat(PaymentRules.receiptLabel(new CashOnDelivery())).isEqualTo("Cash on delivery");
    }

    @Test
    void checksManyPaymentsQuickly() {
        PaymentMethod[] methods = {
            new Card(Network.VISA, "4242"), new Upi("shop@okbank"), new NetBanking("SBI"), new CashOnDelivery()
        };
        long fees = 0;
        for (int i = 0; i < 100_000; i++) {
            if (PaymentRules.check(methods[i % methods.length], 1_000_00) instanceof Approved(long fee)) {
                fees += fee;
            }
        }
        assertThat(fees).isEqualTo(25_000L * (18_00 + 0 + 15_00 + 40_00));
    }
}
