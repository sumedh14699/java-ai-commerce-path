package dev.commercepath.spring.rest;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

// region controller
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final IdempotentOrders orders;

    public OrderController(IdempotentOrders orders) {
        this.orders = orders;
    }

    /** 201 Created, with a Location header that names the new order. A retry gets the same answer. */
    @PostMapping
    public ResponseEntity<Order> place(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                       @Valid @RequestBody OrderRequest request,
                                       UriComponentsBuilder uri) {
        Order order = orders.place(IdempotencyKey.parse(idempotencyKey), request).order();
        URI location = uri.path("/orders/{id}").buildAndExpand(order.id()).toUri();
        return ResponseEntity.created(location).body(order);
    }

    @GetMapping("/{id}")
    public Order get(@PathVariable String id) {
        return orders.find(id);
    }
}
// endregion controller
