package dev.commercepath.dsa.tries;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Both are also checked against the trie on random words in TrieTest. */
class PrefixSearchTest {

    private static final List<String> WORDS = List.of("sofa", "soap", "sock", "socks", "sole", "shoe", "sock");

    @Test
    void findsTheSameWordsBothWays() {
        String[] sorted = PrefixSearch.sortedCopy(WORDS);
        assertThat(PrefixSearch.bruteForce(WORDS, "so", 3)).containsExactly("soap", "sock", "socks");
        assertThat(PrefixSearch.inSortedArray(sorted, "so", 3)).containsExactly("soap", "sock", "socks");
        assertThat(PrefixSearch.inSortedArray(sorted, "sock", 5)).containsExactly("sock", "socks");   // the duplicate once
        assertThat(PrefixSearch.inSortedArray(sorted, "", 10)).containsExactly("shoe", "soap", "sock", "socks", "sofa", "sole");
    }

    @Test
    void handlesNoMatchesEmptyInputAndZeroLimit() {
        String[] sorted = PrefixSearch.sortedCopy(WORDS);
        assertThat(PrefixSearch.inSortedArray(sorted, "t", 3)).isEmpty();          // past the last word
        assertThat(PrefixSearch.inSortedArray(sorted, "a", 3)).isEmpty();          // before the first word
        assertThat(PrefixSearch.inSortedArray(sorted, "sox", 3)).isEmpty();        // inside, but no block
        assertThat(PrefixSearch.inSortedArray(new String[0], "", 3)).isEmpty();
        assertThat(PrefixSearch.bruteForce(List.of(), "a", 3)).isEmpty();
        assertThat(PrefixSearch.bruteForce(WORDS, "so", 0)).isEmpty();
        assertThat(PrefixSearch.inSortedArray(sorted, "so", 0)).isEmpty();
    }
}
