package dev.commercepath.dsa.tries;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/trie.test.ts. */
class TrieTest {

    private static final List<String> WORDS = List.of("sofa", "soap", "sock", "socks", "sole", "shoe");

    private static Trie sample() {
        Trie trie = new Trie();
        WORDS.forEach(trie::insert);
        return trie;
    }

    @Test
    void separatesWordsFromPrefixes() {
        Trie trie = sample();
        assertThat(trie.contains("sock")).isTrue();
        assertThat(trie.contains("soc")).isFalse();      // on the path, but no word ends there
        assertThat(trie.startsWith("soc")).isTrue();
        assertThat(trie.startsWith("sox")).isFalse();
        assertThat(trie.countWithPrefix("so")).isEqualTo(5);
        assertThat(trie.countWithPrefix("sock")).isEqualTo(2);
        assertThat(trie.countWithPrefix("")).isEqualTo(6);
    }

    @Test
    void listsWordsInAlphabeticalOrderUpToALimit() {
        Trie trie = sample();
        assertThat(trie.wordsWithPrefix("so", 3)).containsExactly("soap", "sock", "socks");
        assertThat(trie.wordsWithPrefix("", 10)).containsExactly("shoe", "soap", "sock", "socks", "sofa", "sole");
        assertThat(trie.wordsWithPrefix("sock", 10)).containsExactly("sock", "socks");
        assertThat(trie.wordsWithPrefix("x", 3)).isEmpty();
        assertThat(trie.wordsWithPrefix("so", 0)).isEmpty();
    }

    @Test
    void handlesEmptyTrieOneWordDuplicatesAndTheEmptyWord() {
        Trie empty = new Trie();
        assertThat(empty.contains("")).isFalse();
        assertThat(empty.startsWith("")).isFalse();
        assertThat(empty.wordsWithPrefix("", 5)).isEmpty();

        Trie one = new Trie();
        assertThat(one.insert("mat")).isTrue();
        assertThat(one.insert("mat")).isFalse();          // already there: counts must not double
        assertThat(one.countWithPrefix("m")).isEqualTo(1);
        assertThat(one.insert("")).isTrue();
        assertThat(one.contains("")).isTrue();
        assertThat(one.wordsWithPrefix("", 5)).containsExactly("", "mat");
    }

    @Test
    void removesWordsAndPrunesEmptyBranches() {
        Trie trie = sample();
        assertThat(trie.remove("sock")).isTrue();
        assertThat(trie.contains("sock")).isFalse();
        assertThat(trie.contains("socks")).isTrue();      // the longer word keeps the path
        assertThat(trie.remove("socks")).isTrue();
        assertThat(trie.startsWith("soc")).isFalse();     // nothing passes through any more
        assertThat(trie.remove("socks")).isFalse();
        assertThat(trie.remove("so")).isFalse();
        assertThat(trie.countWithPrefix("so")).isEqualTo(3);
        assertThat(trie.wordsWithPrefix("", 10)).containsExactly("shoe", "soap", "sofa", "sole");
    }

    @Test
    void agreesWithBruteForceAndTheSortedArray() {
        Random random = new Random(43);
        for (int round = 0; round < 300; round++) {
            List<String> words = new ArrayList<>();
            Trie trie = new Trie();
            int count = random.nextInt(40);
            for (int i = 0; i < count; i++) {
                String w = randomWord(random, 5);
                words.add(w);
                trie.insert(w);
            }
            // Remove a few, so pruning is tested too.
            for (int i = 0; i < 5 && !words.isEmpty(); i++) {
                String w = words.get(random.nextInt(words.size()));
                trie.remove(w);
                words.removeIf(w::equals);
            }
            String[] sorted = PrefixSearch.sortedCopy(words);
            for (int q = 0; q < 20; q++) {
                String prefix = randomWord(random, 3);
                int limit = random.nextInt(6);
                List<String> expected = PrefixSearch.bruteForce(words, prefix, limit);
                assertThat(trie.wordsWithPrefix(prefix, limit)).isEqualTo(expected);
                assertThat(PrefixSearch.inSortedArray(sorted, prefix, limit)).isEqualTo(expected);
                assertThat(trie.countWithPrefix(prefix)).isEqualTo((int) words.stream().distinct().filter(w -> w.startsWith(prefix)).count());
            }
        }
    }

    @Test
    void handlesAHundredThousandWords() {
        Random random = new Random(47);
        List<String> words = new ArrayList<>();
        Trie trie = new Trie();
        for (int i = 0; i < 100_000; i++) {
            String w = randomWord(random, 12);
            words.add(w);
            trie.insert(w);
        }
        String[] sorted = PrefixSearch.sortedCopy(words);
        for (int q = 0; q < 200; q++) {
            String prefix = randomWord(random, 3);
            assertThat(trie.wordsWithPrefix(prefix, 10)).isEqualTo(PrefixSearch.inSortedArray(sorted, prefix, 10));
        }
        assertThat(trie.countWithPrefix("")).isEqualTo((int) words.stream().distinct().count());
    }

    /** Short words over a small alphabet, so prefixes are shared often. */
    private static String randomWord(Random random, int maxLength) {
        StringBuilder sb = new StringBuilder();
        int length = random.nextInt(maxLength + 1);
        for (int i = 0; i < length; i++) {
            sb.append((char) ('a' + random.nextInt(4)));
        }
        return sb.toString();
    }
}
