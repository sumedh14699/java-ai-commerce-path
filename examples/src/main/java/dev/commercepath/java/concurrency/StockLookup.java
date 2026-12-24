package dev.commercepath.java.concurrency;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.ToIntFunction;

/** Checks stock for many SKUs with one blocking call each, on virtual threads. */
public final class StockLookup {

    private StockLookup() {}

    // region virtual
    /**
     * One virtual thread per call. A virtual thread that blocks on I/O gives up its carrier
     * thread, so thousands of waiting calls need only a few platform threads. get() rethrows
     * a failed call, so no error is lost.
     */
    public static Map<String, Integer> stockFor(List<String> skus, ToIntFunction<String> blockingCall)
            throws InterruptedException, ExecutionException {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Integer>> calls = new ArrayList<>();
            for (String sku : skus) {
                calls.add(executor.submit(() -> blockingCall.applyAsInt(sku)));
            }
            Map<String, Integer> stock = new LinkedHashMap<>();
            for (int i = 0; i < skus.size(); i++) {
                stock.put(skus.get(i), calls.get(i).get());
            }
            return stock;
        }   // close() waits for every task to finish
    }
    // endregion virtual
}
