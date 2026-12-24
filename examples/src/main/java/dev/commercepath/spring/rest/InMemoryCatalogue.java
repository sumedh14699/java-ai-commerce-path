package dev.commercepath.spring.rest;

import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Two products, enough for the examples. A real service would read a database. */
@Component
public class InMemoryCatalogue implements Catalogue {

    private final Map<String, Product> products = Map.of(
            "RUN-9", new Product("RUN-9", "Trail running shoe", 3_999_00),
            "SOX-1", new Product("SOX-1", "Running socks", 199_00));

    @Override
    public Optional<Product> find(String sku) {
        return Optional.ofNullable(products.get(sku));
    }
}
