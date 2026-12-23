package dev.commercepath.java.collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RecentlyViewedTest {

    @Test
    void startsEmpty() {
        assertThat(new RecentlyViewed(3).newestFirst()).isEmpty();
    }

    @Test
    void listsNewestFirst() {
        RecentlyViewed recent = new RecentlyViewed(3);
        recent.view(Sku.of("A"));
        recent.view(Sku.of("B"));
        assertThat(recent.newestFirst()).containsExactly(Sku.of("B"), Sku.of("A"));
    }

    @Test
    void aRepeatViewMovesTheSkuToTheFrontWithoutDuplicating() {
        RecentlyViewed recent = new RecentlyViewed(3);
        recent.view(Sku.of("A"));
        recent.view(Sku.of("B"));
        recent.view(Sku.of("a"));
        assertThat(recent.newestFirst()).containsExactly(Sku.of("A"), Sku.of("B"));
    }

    @Test
    void dropsTheLeastRecentlyViewedWhenFull() {
        RecentlyViewed recent = new RecentlyViewed(2);
        recent.view(Sku.of("A"));
        recent.view(Sku.of("B"));
        recent.view(Sku.of("A"));  // A is now newer than B
        recent.view(Sku.of("C"));  // evicts B, not A
        assertThat(recent.newestFirst()).containsExactly(Sku.of("C"), Sku.of("A"));
    }

    @Test
    void handlesACapacityOfOne() {
        RecentlyViewed recent = new RecentlyViewed(1);
        recent.view(Sku.of("A"));
        recent.view(Sku.of("B"));
        assertThat(recent.newestFirst()).containsExactly(Sku.of("B"));
    }

    @Test
    void handlesManyViews() {
        RecentlyViewed recent = new RecentlyViewed(5);
        for (int i = 0; i < 100_000; i++) {
            recent.view(Sku.of("SKU-" + (i % 1000)));
        }
        assertThat(recent.newestFirst()).containsExactly(
                Sku.of("SKU-999"), Sku.of("SKU-998"), Sku.of("SKU-997"), Sku.of("SKU-996"), Sku.of("SKU-995"));
    }

    @Test
    void rejectsAZeroCapacity() {
        assertThatThrownBy(() -> new RecentlyViewed(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
