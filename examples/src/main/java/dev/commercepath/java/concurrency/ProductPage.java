package dev.commercepath.java.concurrency;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * Loads what a product page needs from three slow services at the same time, instead of
 * one after another. Price and stock are required; reviews are optional and have a time
 * budget of their own.
 */
public final class ProductPage {

    /** The three remote calls. Each one blocks while it waits for the network. */
    public interface Services {
        long pricePaise(String sku);

        int stock(String sku);

        List<String> reviews(String sku);
    }

    public record View(String sku, long pricePaise, int stock, List<String> reviews) {
        public View {
            reviews = List.copyOf(reviews);
        }
    }

    private final Services services;
    private final Executor executor;
    private final Duration reviewBudget;

    /** The executor is passed in, so these blocking calls never run on the shared common pool. */
    public ProductPage(Services services, Executor executor, Duration reviewBudget) {
        this.services = Objects.requireNonNull(services, "services");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.reviewBudget = Objects.requireNonNull(reviewBudget, "reviewBudget");
    }

    // region load
    public CompletableFuture<View> load(String sku) {
        CompletableFuture<Long> price = CompletableFuture.supplyAsync(() -> services.pricePaise(sku), executor);
        CompletableFuture<Integer> stock = CompletableFuture.supplyAsync(() -> services.stock(sku), executor);
        CompletableFuture<List<String>> reviews = CompletableFuture
                .supplyAsync(() -> services.reviews(sku), executor)
                .completeOnTimeout(List.of(), reviewBudget.toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(error -> List.of());   // a page without reviews is still a page

        return price.thenCombine(stock, (p, s) -> new View(sku, p, s, List.of()))
                .thenCombine(reviews, (view, r) -> new View(sku, view.pricePaise(), view.stock(), r));
    }
    // endregion load
}
