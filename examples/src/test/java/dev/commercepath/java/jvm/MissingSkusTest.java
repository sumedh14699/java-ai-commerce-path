package dev.commercepath.java.jvm;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MissingSkusTest {

    private static final List<String> CATALOGUE = List.of("RUN-7", "RUN-8", "RUN-9", "TRL-2");

    @Test
    void bothVersionsFindTheSameMissingSkusInOrder() {
        List<String> ordered = List.of("RUN-9", "SOX-1", "RUN-7", "CAP-4", "SOX-1");

        assertThat(MissingSkus.slow(CATALOGUE, ordered)).containsExactly("SOX-1", "CAP-4", "SOX-1");
        assertThat(MissingSkus.fast(CATALOGUE, ordered)).containsExactly("SOX-1", "CAP-4", "SOX-1");
    }

    @Test
    void emptyInputs() {
        assertThat(MissingSkus.fast(CATALOGUE, List.of())).isEmpty();
        assertThat(MissingSkus.fast(List.of(), List.of("RUN-7"))).containsExactly("RUN-7");
        assertThat(MissingSkus.slow(List.of(), List.of())).isEmpty();
    }

    @Test
    void everythingKnownMeansNothingMissing() {
        assertThat(MissingSkus.slow(CATALOGUE, CATALOGUE)).isEmpty();
        assertThat(MissingSkus.fast(CATALOGUE, CATALOGUE)).isEmpty();
    }

    @Test
    void theFixGivesTheSameAnswerOnRandomData() {
        Random random = new Random(21);
        for (int round = 0; round < 200; round++) {
            List<String> catalogue = randomSkus(random, random.nextInt(50));
            List<String> ordered = randomSkus(random, random.nextInt(50));

            assertThat(MissingSkus.fast(catalogue, ordered)).isEqualTo(MissingSkus.slow(catalogue, ordered));
        }
    }

    private static List<String> randomSkus(Random random, int count) {
        List<String> skus = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            skus.add("SKU-" + random.nextInt(40));
        }
        return skus;
    }
}
