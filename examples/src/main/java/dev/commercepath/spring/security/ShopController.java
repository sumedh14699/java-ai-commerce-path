package dev.commercepath.spring.security;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Three endpoints with three kinds of protection: none, scope plus ownership, and a staff scope. */
@RestController
public class ShopController {

    private final OrderBook orders;

    public ShopController(OrderBook orders) {
        this.orders = orders;
    }

    /** Anyone may read a product, with or without a token. */
    @GetMapping("/products/{sku}")
    Map<String, String> product(@PathVariable String sku) {
        return Map.of("sku", sku);
    }

    // region ownership
    /**
     * The scope says this client may read orders. Only this check says the order is the caller's own: the
     * customer comes from the token's sub claim, never from the URL or the body. Someone else's order gets the
     * same 404 as a missing one, so the answer does not confirm that the id exists.
     */
    @GetMapping("/orders/{id}")
    ResponseEntity<PlacedOrder> order(@PathVariable String id, @AuthenticationPrincipal Jwt token) {
        return ResponseEntity.of(orders.find(id)
                .filter(order -> order.customerId().equals(token.getSubject())));
    }
    // endregion ownership

    // region refund
    /** Staff only: the URL rule lets any order reader in, and this annotation narrows it further. */
    @PostMapping("/orders/{id}/refund")
    @PreAuthorize("hasAuthority('SCOPE_orders:refund')")
    ResponseEntity<PlacedOrder> refund(@PathVariable String id) {
        return ResponseEntity.of(orders.refund(id));
    }
    // endregion refund
}
