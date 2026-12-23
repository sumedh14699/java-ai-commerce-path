package dev.commercepath.dsa.tries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.tries.Autocomplete.Suggestion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class AutocompleteTest {

    // region usage
    @Test
    void suggestsTheMostSearchedTermsForWhatWasTyped() {
        Autocomplete box = new Autocomplete(3);
        box.record("sofa", 40);
        box.record("socks", 90);
        box.record("soap", 25);
        box.record("solar lamp", 60);
        box.record("shoe rack", 70);
        box.record("  Soap ", 50);                       // normalised to "soap": now 75 in total

        assertThat(box.suggest("so")).containsExactly(
            new Suggestion("socks", 90),
            new Suggestion("soap", 75),
            new Suggestion("solar lamp", 60));
        assertThat(box.suggest("SOL")).containsExactly(new Suggestion("solar lamp", 60));
        assertThat(box.suggest("sx")).isEmpty();
    }
    // endregion usage

    @Test
    void breaksTiesAlphabeticallyAndHandlesEdgeCases() {
        Autocomplete box = new Autocomplete(2);
        assertThat(box.suggest("")).isEmpty();
        box.record("mat", 5);
        box.record("map", 5);
        box.record("mug", 5);
        assertThat(box.suggest("m")).containsExactly(new Suggestion("map", 5), new Suggestion("mat", 5));
        assertThat(box.suggest("")).hasSize(2);
        box.record("   ", 3);                             // nothing left after normalising: ignored
        assertThat(box.suggest("")).hasSize(2);
        assertThatThrownBy(() -> new Autocomplete(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> box.record("mat", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void agreesWithScanningEveryTermAfterRandomUpdates() {
        Random random = new Random(53);
        Autocomplete box = new Autocomplete(4);
        Map<String, Long> counts = new HashMap<>();
        for (int i = 0; i < 20_000; i++) {
            String term = randomTerm(random);
            long searches = 1 + random.nextInt(5);
            box.record(term, searches);
            counts.merge(term, searches, Long::sum);
            if (i % 50 == 0) {
                String prefix = randomTerm(random).substring(0, random.nextInt(3));
                assertThat(box.suggest(prefix)).isEqualTo(byScanning(counts, prefix, 4));
            }
        }
    }

    private static List<Suggestion> byScanning(Map<String, Long> counts, String prefix, int k) {
        List<Suggestion> all = new ArrayList<>();
        counts.forEach((term, n) -> {
            if (term.startsWith(prefix)) {
                all.add(new Suggestion(term, n));
            }
        });
        all.sort(Autocomplete.RANKING);
        return all.subList(0, Math.min(k, all.size()));
    }

    private static String randomTerm(Random random) {
        StringBuilder sb = new StringBuilder();
        int length = 2 + random.nextInt(4);
        for (int i = 0; i < length; i++) {
            sb.append((char) ('a' + random.nextInt(3)));
        }
        return sb.toString();
    }
}
