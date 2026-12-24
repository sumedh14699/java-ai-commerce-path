package dev.commercepath.java.streams;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Each test pins down one behaviour the java-streams lesson describes, on the JDK the
 * examples build with (Java 21). Where the API allows other behaviour, the test says so.
 */
class StreamPitfallsTest {

    // region lazy
    @Test
    void nothingRunsUntilTheTerminalOperationAndThenOneElementAtATime() {
        List<String> log = new ArrayList<>();
        Stream<String> pipeline = Stream.of("run-9", "cap-1", "sock-7", "bag-2")
                .map(sku -> {
                    log.add("map " + sku);
                    return sku.toUpperCase(Locale.ROOT);
                })
                .filter(sku -> {
                    log.add("filter " + sku);
                    return sku.startsWith("S");
                });
        assertThat(log).isEmpty();   // building the pipeline ran nothing

        assertThat(pipeline.findFirst()).contains("SOCK-7");
        assertThat(log).containsExactly(
                "map run-9", "filter RUN-9",
                "map cap-1", "filter CAP-1",
                "map sock-7", "filter SOCK-7");   // bag-2 is never read
    }
    // endregion lazy

    // region sorted-barrier
    @Test
    void sortedHasToSeeEveryElementFirstButDistinctDoesNot() {
        List<String> log = new ArrayList<>();
        Optional<Integer> cheapest = Stream.of(499, 199, 3_499)
                .map(price -> {
                    log.add("read " + price);
                    return price;
                })
                .sorted()
                .map(price -> {
                    log.add("after sort " + price);
                    return price;
                })
                .findFirst();
        assertThat(cheapest).contains(199);
        assertThat(log).containsExactly("read 499", "read 199", "read 3499", "after sort 199");

        List<String> seen = new ArrayList<>();
        Optional<String> firstSku = Stream.of("RUN-9", "RUN-9", "CAP-1")
                .map(sku -> {
                    seen.add("read " + sku);
                    return sku;
                })
                .distinct()   // remembers what it has seen, but passes each new element on at once
                .findFirst();
        assertThat(firstSku).contains("RUN-9");
        assertThat(seen).containsExactly("read RUN-9");
    }
    // endregion sorted-barrier

    // region consumed
    @Test
    void aStreamCanBeUsedOnlyOnce() {
        Stream<String> skus = Stream.of("RUN-9", "CAP-1");
        assertThat(skus.count()).isEqualTo(2);
        assertThatIllegalStateException().isThrownBy(skus::toList);   // make a new stream instead
    }
    // endregion consumed

    // region to-map
    record Product(String sku, String name) {}

    @Test
    void toMapThrowsOnARepeatedKeyAndOnANullValue() {
        List<Product> feed = List.of(new Product("RUN-9", "Trail shoe"), new Product("RUN-9", "Trail shoe v2"));
        assertThatIllegalStateException()
                .isThrownBy(() -> feed.stream().collect(toMap(Product::sku, Product::name)))
                .withMessageContaining("Duplicate key RUN-9");

        Map<String, String> lastWins = feed.stream()
                .collect(toMap(Product::sku, Product::name, (first, second) -> second));
        assertThat(lastWins).containsExactly(Map.entry("RUN-9", "Trail shoe v2"));

        List<Product> missingName = List.of(new Product("CAP-1", null));
        assertThatNullPointerException()
                .isThrownBy(() -> missingName.stream().collect(toMap(Product::sku, Product::name)));
    }
    // endregion to-map

    // region to-list
    @Test
    void theThreeWaysToCollectAListDiffer() {
        List<String> fromStream = Stream.of("RUN-9", null).toList();   // unmodifiable, nulls allowed
        assertThat(fromStream).containsExactly("RUN-9", null);
        assertThat(Stream.of("RUN-9").toList().contains(null)).isFalse();   // asking about null is fine
        assertThatThrownBy(() -> fromStream.add("CAP-1")).isInstanceOf(UnsupportedOperationException.class);

        List<String> fromCollector = Stream.of("RUN-9").collect(Collectors.toList());
        fromCollector.add("CAP-1");   // works today, but the API promises nothing about the list
        assertThat(fromCollector).hasSize(2);

        assertThatNullPointerException()
                .isThrownBy(() -> Stream.of("RUN-9", null).collect(Collectors.toUnmodifiableList()));
    }
    // endregion to-list

    // region grouping-order
    @Test
    void groupingByPromisesNoMapTypeOrOrder() {
        List<String> skus = List.of("SOCK-7", "BAG-2", "RUN-9", "SOCK-3", "BAG-5");
        Map<Character, List<String>> byLetter = skus.stream().collect(groupingBy(s -> s.charAt(0)));
        assertThat(byLetter).isNotInstanceOf(SortedMap.class);   // do not rely on its key order

        TreeMap<Character, List<String>> sorted = skus.stream()
                .collect(groupingBy(s -> s.charAt(0), TreeMap::new, Collectors.toList()));
        assertThat(sorted.keySet()).containsExactly('B', 'R', 'S');
        assertThat(sorted.get('S')).containsExactly("SOCK-7", "SOCK-3");   // encounter order inside a group
    }
    // endregion grouping-order

    // region peek
    @Test
    void peekMayNotRunAtAll() {
        List<String> seen = new ArrayList<>();
        long count = List.of("RUN-9", "CAP-1", "SOCK-7").stream().peek(seen::add).count();
        assertThat(count).isEqualTo(3);
        assertThat(seen).isEmpty();   // count() knew the size from the list, so it skipped the pipeline
    }
    // endregion peek

    // region sum-overflow
    @Test
    void sumWrapsRoundButAddExactThrows() {
        assertThat(LongStream.of(Long.MAX_VALUE, 1).sum()).isEqualTo(Long.MIN_VALUE);   // silently wrong
        assertThatThrownBy(() -> LongStream.of(Long.MAX_VALUE, 1).reduce(0L, Math::addExact))
                .isInstanceOf(ArithmeticException.class);
    }
    // endregion sum-overflow

    // region parallel-pool
    @Test
    void aParallelStreamRunsOnTheCallerAndTheSharedCommonPool() {
        String caller = Thread.currentThread().getName();
        Set<String> threads = ConcurrentHashMap.newKeySet();
        long total = IntStream.range(0, 20_000).parallel()
                .mapToLong(i -> {
                    threads.add(Thread.currentThread().getName());   // recorded for this test only
                    return i;
                })
                .sum();
        assertThat(total).isEqualTo(19_999L * 20_000 / 2);
        assertThat(threads).allMatch(name -> name.equals(caller) || name.startsWith("ForkJoinPool.commonPool-worker-"));
    }
    // endregion parallel-pool

    // region parallel-safe
    @Test
    void collectingKeepsEncounterOrderEvenInParallel() {
        List<Integer> parallel = IntStream.range(0, 100_000).parallel().boxed().toList();
        List<Integer> sequential = IntStream.range(0, 100_000).boxed().toList();
        assertThat(parallel).isEqualTo(sequential);   // no shared ArrayList, no lost elements
        assertThat(Arrays.stream(new int[0]).parallel().sum()).isZero();
    }
    // endregion parallel-safe
}
