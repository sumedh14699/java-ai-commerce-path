package dev.commercepath.spring.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

/**
 * Places orders so that a retried request with the same Idempotency-Key places nothing new. It knows nothing
 * about HTTP: it throws its own exceptions, and the web layer decides which status each one becomes.
 */
@Service
public class IdempotentOrders {

    /** The result of a call: the order, and whether it was placed by an earlier request with the same key. */
    public record Placed(Order order, boolean replayed) {}

    // region attempts
    /** The first request seen for a key, and its order once it has been placed. */
    private record Attempt(OrderRequest request, CompletableFuture<Order> order) {}

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();
    private final Catalogue catalogue;

    public IdempotentOrders(Catalogue catalogue) {
        this.catalogue = catalogue;
    }
    // endregion attempts

    // region place
    public Placed place(String idempotencyKey, OrderRequest request) {
        // Scope the key to the customer, so two customers' keys cannot collide. This example has no login, so the
        // customerId from the body stands in for the signed-in customer. A real service takes it from the
        // authenticated user instead: a client can put any customerId it likes in the body.
        String scopedKey = request.customerId() + ":" + idempotencyKey;
        Attempt mine = new Attempt(request, new CompletableFuture<>());
        Attempt first = attempts.putIfAbsent(scopedKey, mine);   // atomic: only one request can be first

        if (first == null) {
            try {
                Order order = create(request);
                mine.order().complete(order);
                return new Placed(order, false);
            } catch (RuntimeException e) {
                attempts.remove(scopedKey, mine);   // nothing was placed, so the same key may be used again
                mine.order().completeExceptionally(e);
                throw e;
            }
        }
        if (!first.request().equals(request)) {
            throw new KeyReusedException();
        }
        if (!first.order().isDone() || first.order().isCompletedExceptionally()) {
            throw new RequestInProgressException();
        }
        return new Placed(first.order().join(), true);
    }
    // endregion place

    public Order find(String id) {
        Order order = orders.get(id);
        if (order == null) {
            throw new OrderNotFoundException(id);
        }
        return order;
    }

    private Order create(OrderRequest request) {
        long total = 0;
        List<OrderRequest.Line> lines = new ArrayList<>();
        for (OrderRequest.Line line : request.lines()) {
            Catalogue.Product product = catalogue.find(line.sku()).orElseThrow(() -> new UnknownSkuException(line.sku()));
            total = Math.addExact(total, Math.multiplyExact(product.pricePaise(), line.quantity()));
            lines.add(line);
        }
        Order order = new Order("ord-" + ids.incrementAndGet(), request.customerId(), List.copyOf(lines), total);
        orders.put(order.id(), order);
        return order;
    }

    public static final class KeyReusedException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        KeyReusedException() {
            super("This Idempotency-Key was already used with a different request");
        }
    }

    public static final class RequestInProgressException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        RequestInProgressException() {
            super("A request with this Idempotency-Key is still being processed");
        }
    }

    public static final class UnknownSkuException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        UnknownSkuException(String sku) {
            super("There is no product " + sku);
        }
    }

    public static final class OrderNotFoundException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        OrderNotFoundException(String id) {
            super("There is no order " + id);
        }
    }
}
