package dev.commercepath.capstone.agent;

import static dev.commercepath.capstone.agent.OrderApprovalTest.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CheckoutsTest {

    final Shop shop = Shop.withSampleCatalogue();
    final Checkouts checkouts = new Checkouts(shop, Duration.ofMinutes(15));

    // region freeze-test
    @Test
    void aCartChangedAfterThePauseDoesNotChangeTheOrder() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        Checkouts.Checkout shown = checkouts.prepare("c-1", NOW);

        // While the customer reads it, another tab adds a pair,
        // and the price goes up.
        shop.addToCart("c-1", "RG-5", "8", 1);
        shop.changePrice("TR-2", 3_999);

        Checkouts.Order order =
                checkouts.confirm(shown.id(), "c-1", NOW.plusSeconds(60));

        assertThat(order.lines()).isEqualTo(shown.lines()); // what was shown
        assertThat(order.totalRupees()).isEqualTo(3_499);
    }
    // endregion freeze-test

    // region confirm-test
    @Test
    void confirmingTwiceReturnsTheSameOrder() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        String id = checkouts.prepare("c-1", NOW).id();

        Checkouts.Order first = checkouts.confirm(id, "c-1", NOW);
        Checkouts.Order again = checkouts.confirm(id, "c-1", NOW.plusSeconds(5));

        assertThat(again).isEqualTo(first);
        assertThat(checkouts.orders()).hasSize(1);
        // Even after the checkout expired, a retry gets its answer back.
        assertThat(checkouts.confirm(id, "c-1", NOW.plus(Duration.ofHours(1))))
                .isEqualTo(first);
    }

    @Test
    void onlyTheCustomerItWasPreparedForCanConfirmIt() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        String id = checkouts.prepare("c-1", NOW).id();

        assertThatThrownBy(() -> checkouts.confirm(id, "c-2", NOW))
                .isInstanceOf(ShopException.class)
                .hasMessage("There is no checkout C-101 for this customer");
        assertThat(checkouts.orders()).isEmpty();
    }

    @Test
    void anExpiredCheckoutOrdersNothing() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        String id = checkouts.prepare("c-1", NOW).id();

        Instant expired = NOW.plus(Duration.ofMinutes(15));
        assertThatThrownBy(() -> checkouts.confirm(id, "c-1", expired))
                .hasMessage("Checkout C-101 has expired. Nothing was ordered");
        assertThat(checkouts.orders()).isEmpty();
    }

    @Test
    void aDeclinedCheckoutCanNeverBeConfirmed() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        String id = checkouts.prepare("c-1", NOW).id();

        checkouts.decline(id, "c-1");

        assertThatThrownBy(() -> checkouts.confirm(id, "c-1", NOW))
                .hasMessage("Checkout C-101 was declined. Nothing was ordered");
        assertThat(checkouts.orders()).isEmpty();
    }
    // endregion confirm-test

    @Test
    void anOrderedCheckoutCannotBeDeclined() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        String id = checkouts.prepare("c-1", NOW).id();
        checkouts.confirm(id, "c-1", NOW);

        assertThatThrownBy(() -> checkouts.decline(id, "c-1"))
                .hasMessage("Checkout C-101 is already ordered; cancel the order instead");
        assertThatThrownBy(() -> checkouts.decline(id, "c-2"))
                .hasMessage("There is no checkout C-101 for this customer");
    }

    @Test
    void anEmptyCartCannotBeCheckedOut() {
        assertThatThrownBy(() -> checkouts.prepare("c-1", NOW))
                .isInstanceOf(ShopException.class)
                .hasMessage("The cart is empty");
    }
}
