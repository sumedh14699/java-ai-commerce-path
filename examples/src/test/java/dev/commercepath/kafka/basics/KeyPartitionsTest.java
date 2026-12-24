package dev.commercepath.kafka.basics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class KeyPartitionsTest {

    // region formula-test
    @Test
    void theSameKeyAlwaysGetsTheSamePartition() {
        assertThat(KeyPartitions.partitionFor("ord-1", 6)).isEqualTo(KeyPartitions.partitionFor("ord-1", 6));

        Set<Integer> used = new HashSet<>();
        for (int i = 1; i <= 100; i++) {
            used.add(KeyPartitions.partitionFor("ord-" + i, 6));
        }
        assertThat(used).containsExactlyInAnyOrder(0, 1, 2, 3, 4, 5);   // and many keys spread over all of them
    }

    @Test
    void addingPartitionsMovesMostKeys() {
        int moved = 0;
        for (int i = 1; i <= 100; i++) {
            if (KeyPartitions.partitionFor("ord-" + i, 6) != KeyPartitions.partitionFor("ord-" + i, 8)) {
                moved++;
            }
        }
        assertThat(moved).isGreaterThan(50);
    }
    // endregion formula-test
}
