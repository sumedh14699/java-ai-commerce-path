package dev.commercepath.java.collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;

/**
 * Each test pins down one behaviour the java-collections lesson describes,
 * so the page cannot drift from what the JDK actually does.
 */
class EqualityPitfallsTest {

    // region bigdecimal
    @Test
    void bigDecimalEqualsComparesScaleButCompareToDoesNot() {
        BigDecimal a = new BigDecimal("499.0");
        BigDecimal b = new BigDecimal("499.00");
        assertThat(a.equals(b)).isFalse();
        assertThat(a.compareTo(b)).isZero();

        assertThat(new HashSet<>(List.of(a, b))).hasSize(2);  // uses equals and hashCode
        assertThat(new TreeSet<>(List.of(a, b))).hasSize(1);  // uses compareTo
        assertThat(Money.distinctAmounts(List.of(a, b))).hasSize(1);
    }
    // endregion bigdecimal

    @Test
    void normalisingRefusesToRoundAwayMoney() {
        assertThatThrownBy(() -> Money.normalise(new BigDecimal("499.005")))
                .isInstanceOf(ArithmeticException.class);
    }

    // region mutable-key
    /** A key whose hash code depends on a field that can change. Do not do this. */
    static final class MutableKey {
        String code;

        MutableKey(String code) {
            this.code = code;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof MutableKey other && Objects.equals(code, other.code);
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(code);
        }
    }

    @Test
    void changingAKeyAfterInsertingItLosesTheEntry() {
        Map<MutableKey, String> map = new HashMap<>();
        MutableKey key = new MutableKey("RUN-9");
        map.put(key, "Trail runner");

        key.code = "RUN-10";  // the entry stays in the bucket for the old hash

        assertThat(map.get(key)).isNull();
        assertThat(map.get(new MutableKey("RUN-9"))).isNull();
        assertThat(map).hasSize(1);  // still there, but unreachable by lookup
    }
    // endregion mutable-key

    // region no-hashcode
    /** Overrides equals but not hashCode. javac -Xlint:overrides warns about exactly this. */
    @SuppressWarnings("overrides")
    static final class SkuWithoutHashCode {
        final String code;

        SkuWithoutHashCode(String code) {
            this.code = code;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof SkuWithoutHashCode other && code.equals(other.code);
        }
    }

    @Test
    void equalsWithoutHashCodeBreaksHashSets() {
        Set<SkuWithoutHashCode> skus = new HashSet<>();
        skus.add(new SkuWithoutHashCode("RUN-9"));
        skus.add(new SkuWithoutHashCode("RUN-9"));

        assertThat(new SkuWithoutHashCode("RUN-9")).isEqualTo(new SkuWithoutHashCode("RUN-9"));
        assertThat(skus).hasSize(2);  // two "equal" objects, two identity hash codes, two buckets
        assertThat(skus.contains(new SkuWithoutHashCode("RUN-9"))).isFalse();
    }
    // endregion no-hashcode

    @Test
    void arraysUseIdentityEqualsSoTheyMakeBadKeys() {
        Map<Object, String> map = new HashMap<>();
        map.put(new int[] {1, 2}, "array");
        map.put(List.of(1, 2), "list");
        assertThat(map.get(new int[] {1, 2})).isNull();
        assertThat(map.get(List.of(1, 2))).isEqualTo("list");
        assertThat(Arrays.equals(new int[] {1, 2}, new int[] {1, 2})).isTrue();
    }

    @Test
    void recordsAreEqualByValue() {
        assertThat(Sku.of("run-9")).isEqualTo(Sku.of(" RUN-9")).hasSameHashCodeAs(Sku.of("RUN-9"));
    }

    // region factories
    @Test
    void factoryCollectionsAreUnmodifiableAndRejectNulls() {
        assertThatThrownBy(() -> List.of("a").add("b")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> List.of("a", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> List.of("a").contains(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Map.of("k", 1, "k", 2)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void arraysAsListIsFixedSizeButWritable() {
        List<String> list = Arrays.asList("a", "b");
        list.set(0, "z");
        assertThat(list).containsExactly("z", "b");
        assertThatThrownBy(() -> list.add("c")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void anUnmodifiableViewStillShowsChangesButACopyDoesNot() {
        List<String> source = new ArrayList<>(List.of("a"));
        List<String> view = Collections.unmodifiableList(source);
        List<String> copy = List.copyOf(source);
        source.add("b");
        assertThat(view).containsExactly("a", "b");
        assertThat(copy).containsExactly("a");
    }
    // endregion factories

    // region fail-fast
    @Test
    void removingInsideAForEachLoopFailsFast() {
        List<String> skus = new ArrayList<>(List.of("A", "B", "C"));
        assertThatThrownBy(() -> {
            for (String sku : skus) {
                if (sku.equals("A")) {
                    skus.remove(sku);
                }
            }
        }).isInstanceOf(ConcurrentModificationException.class);

        skus.removeIf(sku -> sku.equals("A"));
        assertThat(skus).containsExactly("B", "C");
    }
    // endregion fail-fast

    // region access-order
    @Test
    void readingAnAccessOrderedMapWhileIteratingFailsFast() {
        Map<String, Integer> lru = new LinkedHashMap<>(16, 0.75f, true);
        lru.put("A", 1);
        lru.put("B", 2);
        lru.put("C", 3);
        assertThatThrownBy(() -> {
            for (String key : lru.keySet()) {
                lru.get(key);  // in access order, get moves the entry: a structural change
            }
        }).isInstanceOf(ConcurrentModificationException.class);

        // The first get had already moved A to the newest end before the exception.
        assertThat(lru.keySet()).containsExactly("B", "C", "A");
    }
    // endregion access-order

    // region concurrent
    @Test
    void concurrentHashMapRejectsNullsAndMergeIsAtomic() throws InterruptedException {
        Map<String, Integer> counts = new ConcurrentHashMap<>();
        assertThatThrownBy(() -> counts.put("k", null)).isInstanceOf(NullPointerException.class);

        Thread[] threads = new Thread[8];
        for (int t = 0; t < threads.length; t++) {
            threads[t] = Thread.ofVirtual().start(() -> {
                for (int i = 0; i < 1_000; i++) {
                    counts.merge("views", 1, Integer::sum);  // one atomic read-modify-write
                }
            });
        }
        for (Thread thread : threads) {
            thread.join();
        }
        assertThat(counts.get("views")).isEqualTo(8_000);
    }
    // endregion concurrent

    @Test
    void duplicateElementsCollapseInASet() {
        Set<Sku> skus = new HashSet<>(List.of(Sku.of("a"), Sku.of("A"), Sku.of(" a ")));
        assertThat(skus).containsExactly(Sku.of("A"));
    }
}
