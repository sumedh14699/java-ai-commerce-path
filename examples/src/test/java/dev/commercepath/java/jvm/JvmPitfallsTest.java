package dev.commercepath.java.jvm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;

/** Each test shows a JVM failure from the lesson, and the evidence it leaves behind. */
class JvmPitfallsTest {

    // region recursion
    /** The tempting version: walk up with recursion and trust the data to be a tree. */
    static int recursiveDepth(Map<String, String> parentOf, String category) {
        String parent = parentOf.get(category);
        return parent == null ? 0 : 1 + recursiveDepth(parentOf, parent);
    }

    @Test
    void aLoopInCategoryDataOverflowsTheThreadStack() {
        Map<String, String> looped = Map.of("shoes", "footwear", "footwear", "shoes");

        assertThatThrownBy(() -> recursiveDepth(looped, "shoes")).isInstanceOf(StackOverflowError.class);
        assertThatThrownBy(() -> CategoryDepth.depth(looped, "shoes"))
                .isInstanceOf(IllegalStateException.class);   // the loop version names the problem
    }
    // endregion recursion

    // region unbounded
    /** A cache with no limit, held by a long-lived object, keeps everything it was ever given. */
    static final class SearchCache {
        private final Map<String, List<String>> results = new HashMap<>();

        List<String> search(String query) {
            return results.computeIfAbsent(query, q -> List.of("result for " + q));
        }

        int size() {
            return results.size();
        }
    }

    @Test
    void anUnboundedCacheGrowsWithEveryNewKey() {
        SearchCache cache = new SearchCache();
        for (int i = 0; i < 10_000; i++) {
            cache.search("running shoes size " + i);   // users type endless variations
        }

        assertThat(cache.size()).isEqualTo(10_000);   // nothing is ever removed, so the GC can never free it
    }
    // endregion unbounded

    // region array-limit
    @Test
    void theOutOfMemoryMessageSaysWhichLimitWasHit() {
        assertThatThrownBy(() -> {
            long[] prices = new long[Integer.MAX_VALUE];
            prices[0] = 1;
        })
                .isInstanceOf(OutOfMemoryError.class)
                .hasMessage("Requested array size exceeds VM limit");
    }
    // endregion array-limit

    // region boxing
    @Test
    void boxedNumbersAllocateFarMoreThanPrimitives() {
        int count = 100_000;

        long boxed = bytesAllocatedBy(() -> {
            List<Long> prices = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                prices.add(1_000L + i);   // each value above 127 is a new Long object
            }
            return prices.size();
        });
        long primitive = bytesAllocatedBy(() -> {
            long[] prices = new long[count];
            for (int i = 0; i < count; i++) {
                prices[i] = 1_000L + i;
            }
            return prices.length;
        });

        assertThat(primitive).isGreaterThanOrEqualTo(8L * count);   // the long[] itself
        assertThat(boxed).isGreaterThan(2 * primitive);
    }

    /** Bytes the current thread allocated while running the work, as HotSpot counts them. */
    static long bytesAllocatedBy(LongSupplier work) {
        com.sun.management.ThreadMXBean threads =
                (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().threadId();
        long before = threads.getThreadAllocatedBytes(id);
        long result = work.getAsLong();
        long after = threads.getThreadAllocatedBytes(id);
        assertThat(result).isPositive();   // use the result so the work cannot be skipped
        return after - before;
    }
    // endregion boxing
}
