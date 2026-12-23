package dev.commercepath.dsa.linkedlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same operations are replayed by the visualizer test in tests/unit/algorithms/linked-list.test.ts. */
class LruCacheTest {

    // region usage
    @Test
    void evictsTheLeastRecentlyUsedProduct() {
        LruCache<String, String> recent = new LruCache<>(2);
        recent.put("RUN-9", "Running shoe");
        recent.put("SOCK-7", "Ankle socks");
        assertThat(recent.get("RUN-9")).contains("Running shoe");   // RUN-9 is now the most recent
        recent.put("CAP-1", "Cap");                                 // full: SOCK-7 goes
        assertThat(recent.get("SOCK-7")).isEmpty();
        assertThat(recent.keysOldestFirst()).containsExactly("RUN-9", "CAP-1");
    }
    // endregion usage

    @Test
    void updatingAKeyMakesItRecentWithoutGrowing() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("A", 10);
        assertThat(cache.size()).isEqualTo(2);
        cache.put("C", 3);                       // B is the oldest now
        assertThat(cache.keysOldestFirst()).containsExactly("A", "C");
        assertThat(cache.get("A")).contains(10);
    }

    @Test
    void worksWithCapacityOne() {
        LruCache<String, Integer> cache = new LruCache<>(1);
        cache.put("A", 1);
        cache.put("B", 2);
        assertThat(cache.get("A")).isEmpty();
        assertThat(cache.get("B")).contains(2);
        assertThat(cache.size()).isEqualTo(1);
    }

    @Test
    void handlesAnEmptyCacheAndBadInput() {
        LruCache<String, Integer> cache = new LruCache<>(3);
        assertThat(cache.get("missing")).isEmpty();
        assertThat(cache.keysOldestFirst()).isEmpty();
        assertThatThrownBy(() -> new LruCache<String, Integer>(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cache.put(null, 1)).isInstanceOf(NullPointerException.class);
    }

    // region reference
    @Test
    void behavesLikeAnAccessOrderLinkedHashMap() {
        int capacity = 4;
        Map<Integer, Integer> reference = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, Integer> eldest) {
                return size() > capacity;
            }
        };
        LruCache<Integer, Integer> cache = new LruCache<>(capacity);
        Random random = new Random(42);
        for (int op = 0; op < 100_000; op++) {
            int key = random.nextInt(8);
            if (random.nextBoolean()) {
                cache.put(key, op);
                reference.put(key, op);
            } else {
                assertThat(cache.get(key)).isEqualTo(Optional.ofNullable(reference.get(key)));
            }
            assertThat(cache.keysOldestFirst()).isEqualTo(new ArrayList<>(reference.keySet()));
        }
    }
    // endregion reference
}
