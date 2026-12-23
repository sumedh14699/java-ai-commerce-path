package dev.commercepath.java.collections;

import java.math.BigDecimal;
import java.util.Objects;

/** A sellable product. The price is normalised to two decimal places by {@link Money#normalise}. */
public record Product(Sku sku, String name, String category, BigDecimal price) {

    public Product {
        Objects.requireNonNull(sku, "sku");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(category, "category");
        price = Money.normalise(price);
    }
}
