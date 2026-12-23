package dev.commercepath.java.collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogueTest {

    private static Product product(String sku, String name, String category, String price) {
        return new Product(Sku.of(sku), name, category, new BigDecimal(price));
    }

    private final Catalogue catalogue = Catalogue.of(List.of(
            product("RUN-9", "Trail runner, size 9", "Shoes", "3999"),
            product("RUN-10", "Trail runner, size 10", "Shoes", "3999.00"),
            product("SOCK-3", "Running socks, 3 pack", "Accessories", "499.0")));

    @Test
    void findsProductsBySkuWhateverTheSpacingOrCase() {
        assertThat(catalogue.find(Sku.of(" run-9 "))).map(Product::name).contains("Trail runner, size 9");
        assertThat(catalogue.find(Sku.of("NOPE"))).isEmpty();
    }

    @Test
    void keepsTheRequestedOrderAndSkipsUnknownSkus() {
        List<Product> found = catalogue.findAll(List.of(Sku.of("SOCK-3"), Sku.of("GONE"), Sku.of("RUN-10")));
        assertThat(found).extracting(p -> p.sku().code()).containsExactly("SOCK-3", "RUN-10");
    }

    @Test
    void handlesAnEmptyCatalogue() {
        Catalogue empty = Catalogue.of(List.of());
        assertThat(empty.size()).isZero();
        assertThat(empty.findAll(List.of(Sku.of("RUN-9")))).isEmpty();
        assertThat(empty.byCategory()).isEmpty();
    }

    @Test
    void rejectsDuplicateSkus() {
        assertThatThrownBy(() -> Catalogue.of(List.of(
                product("RUN-9", "First", "Shoes", "1"),
                product("run-9", "Second", "Shoes", "2"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate SKU RUN-9");
    }

    @Test
    void groupsByCategoryInAlphabeticalOrder() {
        assertThat(catalogue.byCategory().keySet()).containsExactly("Accessories", "Shoes");
        assertThat(catalogue.byCategory().get("Shoes")).extracting(p -> p.sku().code())
                .containsExactly("RUN-10", "RUN-9");
    }

    @Test
    void normalisesPricesSoEqualAmountsAreEqual() {
        assertThat(catalogue.find(Sku.of("RUN-9")).orElseThrow().price())
                .isEqualTo(catalogue.find(Sku.of("RUN-10")).orElseThrow().price());
    }

    @Test
    void callersCannotChangeTheCatalogue() {
        catalogue.byCategory().get("Shoes").clear();  // each call builds fresh lists
        assertThat(catalogue.byCategory().get("Shoes")).hasSize(2);
        assertThat(catalogue.find(Sku.of("RUN-9"))).isPresent();
    }

    @Test
    void looksUpALargeCatalogue() {
        List<Product> products = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            products.add(product("SKU-" + i, "Product " + i, "Category " + (i % 50), "10.00"));
        }
        Catalogue big = Catalogue.of(products);
        List<Sku> wanted = List.of(Sku.of("sku-99999"), Sku.of("SKU-0"), Sku.of("SKU-50000"));
        assertThat(big.findAll(wanted)).extracting(Product::name)
                .containsExactly("Product 99999", "Product 0", "Product 50000");
        assertThat(big.byCategory()).hasSize(50);
    }
}
