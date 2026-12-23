package dev.commercepath.dsa.tries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Search box suggestions: the k most searched terms that start with what the shopper has typed.
 * Each trie node keeps its own top k, so a lookup costs one step per typed character, however
 * many terms there are. The price is memory, and extra work on every update.
 */
public final class Autocomplete {

    // region model
    public record Suggestion(String term, long searches) {
    }

    /** Most searched first; equal counts in alphabetical order. */
    static final Comparator<Suggestion> RANKING =
        Comparator.comparingLong(Suggestion::searches).reversed().thenComparing(Suggestion::term);

    private static final class Node {
        final Map<Character, Node> children = new HashMap<>();
        final List<Suggestion> top = new ArrayList<>();      // at most k, best first
    }

    private final Node root = new Node();
    private final Map<String, Long> counts = new HashMap<>();
    private final int k;

    public Autocomplete(int k) {
        if (k < 1) {
            throw new IllegalArgumentException("k must be at least 1, got " + k);
        }
        this.k = k;
    }
    // endregion model

    // region record
    /** Adds searches to a term's count, then refreshes the top list of every node on its path. */
    public void record(String rawTerm, long searches) {
        if (searches < 1) {
            throw new IllegalArgumentException("searches must be at least 1");   // counts only ever grow
        }
        String term = normalise(rawTerm);
        if (term.isEmpty()) {
            return;
        }
        Suggestion updated = new Suggestion(term, counts.merge(term, searches, Math::addExact));
        Node node = root;
        refresh(node.top, updated);
        for (int i = 0; i < term.length(); i++) {
            node = node.children.computeIfAbsent(term.charAt(i), c -> new Node());
            refresh(node.top, updated);
        }
    }

    private void refresh(List<Suggestion> top, Suggestion updated) {
        top.removeIf(s -> s.term().equals(updated.term()));     // its old count, if it was listed
        top.add(updated);
        top.sort(RANKING);
        if (top.size() > k) {
            top.remove(top.size() - 1);
        }
    }
    // endregion record

    // region suggest
    /** O(length of the prefix): walk to its node and return the list kept there. */
    public List<Suggestion> suggest(String rawPrefix) {
        String prefix = normalise(rawPrefix);
        Node node = root;
        for (int i = 0; i < prefix.length(); i++) {
            node = node.children.get(prefix.charAt(i));
            if (node == null) {
                return List.of();
            }
        }
        return List.copyOf(node.top);
    }

    /** "  Running   SHOES " and "running shoes" are the same search. */
    static String normalise(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
    // endregion suggest
}
