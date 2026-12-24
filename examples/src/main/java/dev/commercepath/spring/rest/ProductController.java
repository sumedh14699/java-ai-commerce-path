package dev.commercepath.spring.rest;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// region versions
@RestController
@RequestMapping("/products")
public class ProductController {

    /** Version 1.0 sent the price as a whole number of paise. */
    public record ProductV1(String sku, String name, long pricePaise) {}

    /** Version 2.0 sends an amount and a currency, so the API can sell in more than one currency. */
    public record ProductV2(String sku, String name, Money price) {}

    /** The amount is a string, so no client reads 3999.00 into a floating-point number. */
    public record Money(String amount, String currency) {}

    private final Catalogue catalogue;

    public ProductController(Catalogue catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping(path = "/{sku}", version = "1.0")
    public ProductV1 getV1(@PathVariable String sku) {
        Catalogue.Product product = find(sku);
        return new ProductV1(product.sku(), product.name(), product.pricePaise());
    }

    @GetMapping(path = "/{sku}", version = "2.0+")   // 2.0 and any later version that has no method of its own
    public ProductV2 getV2(@PathVariable String sku) {
        Catalogue.Product product = find(sku);
        String rupees = BigDecimal.valueOf(product.pricePaise(), 2).toPlainString();
        return new ProductV2(product.sku(), product.name(), new Money(rupees, "INR"));
    }
    // endregion versions

    private Catalogue.Product find(String sku) {
        return catalogue.find(sku).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no product " + sku));
    }
}
