package dev.commercepath.dsa.hashing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DuplicateEventFilterTest {

    @Test
    void acceptsAnEventOnceAndSkipsRepeats() {
        DuplicateEventFilter filter = new DuplicateEventFilter(100);
        assertThat(filter.firstTime("order-placed:1001")).isTrue();
        assertThat(filter.firstTime("order-placed:1002")).isTrue();
        assertThat(filter.firstTime("order-placed:1001")).isFalse();
    }

    @Test
    void forgetsTheOldestIdOnceFull() {
        DuplicateEventFilter filter = new DuplicateEventFilter(2);
        filter.firstTime("a");
        filter.firstTime("b");
        filter.firstTime("c");                       // "a" is forgotten
        assertThat(filter.firstTime("b")).isFalse(); // still remembered
        assertThat(filter.firstTime("a")).isTrue();  // forgotten, so accepted again: the documented trade-off
    }

    @Test
    void aRepeatDoesNotRefreshAnId() {
        DuplicateEventFilter filter = new DuplicateEventFilter(2);
        filter.firstTime("a");
        filter.firstTime("b");
        filter.firstTime("a");                       // repeat: insertion order is unchanged
        filter.firstTime("c");                       // evicts "a", the oldest insertion
        assertThat(filter.firstTime("a")).isTrue();
    }

    @Test
    void rejectsAZeroCapacity() {
        assertThatThrownBy(() -> new DuplicateEventFilter(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void handlesManyEvents() {
        DuplicateEventFilter filter = new DuplicateEventFilter(10_000);
        int accepted = 0;
        for (int i = 0; i < 100_000; i++) {
            if (filter.firstTime("evt-" + (i % 5_000))) {
                accepted++;
            }
        }
        assertThat(accepted).isEqualTo(5_000);  // every repeat is within the last 10,000 IDs
    }
}
