package dev.commercepath.java.modern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import dev.commercepath.java.modern.PaymentMethod.CashOnDelivery;
import dev.commercepath.java.modern.PaymentMethod.Card;
import dev.commercepath.java.modern.PaymentMethod.NetBanking;
import dev.commercepath.java.modern.PaymentMethod.Network;
import dev.commercepath.java.modern.PaymentMethod.Upi;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PaymentMethodTest {

    @Test
    void isSealedToExactlyFourRecords() {
        assertThat(PaymentMethod.class.isSealed()).isTrue();
        assertThat(Arrays.stream(PaymentMethod.class.getPermittedSubclasses()).map(Class::getSimpleName))
                .containsExactlyInAnyOrder("Card", "Upi", "NetBanking", "CashOnDelivery");
        assertThat(Arrays.stream(PaymentMethod.class.getPermittedSubclasses()).allMatch(Class::isRecord)).isTrue();
    }

    @Test
    void comparesByValue() {
        assertThat(new Card(Network.VISA, "4242")).isEqualTo(new Card(Network.VISA, "4242"));
        assertThat(new Card(Network.VISA, "4242")).isNotEqualTo(new Card(Network.RUPAY, "4242"));
        assertThat(new CashOnDelivery()).isEqualTo(new CashOnDelivery());
        assertThat(new Upi("shop@okbank").toString()).isEqualTo("Upi[address=shop@okbank]");
    }

    @Test
    void rejectsBadValuesWhenBuilt() {
        assertThatNullPointerException().isThrownBy(() -> new Card(null, "4242"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Card(Network.VISA, "424"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Card(Network.VISA, "42a2"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Card(Network.VISA, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new Upi("no-at-sign"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Upi(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new NetBanking(" "));
    }
}
