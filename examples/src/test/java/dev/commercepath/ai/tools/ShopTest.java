package dev.commercepath.ai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.Shop.ProductMatch;
import org.junit.jupiter.api.Test;

class ShopTest {

    final Shop shop = Shop.withSampleCatalogue();

    @Test
    void searchMatchesEveryWordAndFiltersByPriceAndSizeInStock() {
        assertThat(shop.search("running shoes", 4_000L, "9")).extracting(ProductMatch::sku).containsExactly("TR-2");
        assertThat(shop.search("running shoes", null, null)).extracting(ProductMatch::sku)
                .containsExactly("TR-2", "RG-5", "KS-3");
        assertThat(shop.search("trail", null, "10")).isEmpty(); // UK 10 is sold out
        assertThat(shop.search("Trail", null, null).getFirst().sizesInStock()).containsExactly("8", "9");
    }

    @Test
    void theCartTotalIsWorkedOutByTheShop() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        Shop.Cart cart = shop.addToCart("c-1", "CW-1", "9", 2);

        assertThat(cart.totalRupees()).isEqualTo(3_499 + 2 * 2_199);
        assertThat(cart.describe())
                .isEqualTo("1 x Trail Runner 2, UK 9, ₹3,499. 2 x City Walker, UK 9, ₹4,398. Total ₹7,897");
    }

    @Test
    void theCartRefusesUnknownProductsSillyQuantitiesAndMoreThanTheStock() {
        assertThatThrownBy(() -> shop.addToCart("c-1", "XX-9", "9", 1)).hasMessage("No product has the code XX-9");
        assertThatThrownBy(() -> shop.addToCart("c-1", "TR-2", "9", 50))
                .hasMessage("You can order 1 to 5 pairs at a time");
        shop.addToCart("c-1", "TR-2", "9", 2);
        assertThatThrownBy(() -> shop.addToCart("c-1", "TR-2", "9", 1))
                .isInstanceOf(ShopException.class)
                .hasMessage("Only 2 pairs of Trail Runner 2 in UK 9 are in stock");
    }

    // region order-test
    @Test
    void anOrderNeedsTheTotalTheCustomerApproved() {
        shop.addToCart("c-1", "TR-2", "9", 1);

        assertThatThrownBy(() -> shop.placeOrder("c-1", 1)).hasMessageStartingWith("The total changed from ₹1 to ₹3,499");
        Shop.Order order = shop.placeOrder("c-1", 3_499);

        assertThat(order.id()).isEqualTo("O-1001");
        assertThat(shop.stock("TR-2", "9")).isEqualTo(1);
        assertThat(shop.cart("c-1").lines()).isEmpty();
        assertThatThrownBy(() -> shop.placeOrder("c-1", 3_499)).hasMessage("The cart is empty"); // no second order
    }

    @Test
    void aPriceChangeAfterApprovalStopsTheOrder() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        shop.changePrice("TR-2", 3_999);

        assertThatThrownBy(() -> shop.placeOrder("c-1", 3_499))
                .hasMessage("The total changed from ₹3,499 to ₹3,999 after the customer approved it. Nothing was ordered");
        assertThat(shop.orders()).isEmpty();
    }
    // endregion order-test
}
