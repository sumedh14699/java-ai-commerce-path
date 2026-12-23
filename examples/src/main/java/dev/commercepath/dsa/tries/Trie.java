package dev.commercepath.dsa.tries;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A trie (prefix tree) of words. Each edge is one character, so every word that starts with
 * the same prefix shares the same path from the root. Finding the node for a prefix takes one
 * step per character, however many words are stored.
 */
public final class Trie {

    // region node
    private static final class Node {
        final TreeMap<Character, Node> children = new TreeMap<>();   // sorted, so words come out in order
        boolean endsWord;                                             // a word ends exactly here
        int passing;                                                  // words that pass through or end here
    }

    private final Node root = new Node();
    // endregion node

    // region insert
    /** Adds a word. Returns false if it was already there. */
    public boolean insert(String word) {
        if (contains(word)) {
            return false;
        }
        Node node = root;
        node.passing++;
        for (int i = 0; i < word.length(); i++) {
            node = node.children.computeIfAbsent(word.charAt(i), c -> new Node());
            node.passing++;
        }
        node.endsWord = true;
        return true;
    }
    // endregion insert

    // region lookup
    /** The node at the end of the prefix's path, or null if no word starts with it. */
    private Node find(String prefix) {
        Node node = root;
        for (int i = 0; i < prefix.length() && node != null; i++) {
            node = node.children.get(prefix.charAt(i));
        }
        return node;
    }

    public boolean contains(String word) {
        Node node = find(word);
        return node != null && node.endsWord;      // the path alone is not enough: "car" is on the way to "cart"
    }

    public boolean startsWith(String prefix) {
        Node node = find(prefix);
        return node != null && node.passing > 0;
    }

    public int countWithPrefix(String prefix) {
        Node node = find(prefix);
        return node == null ? 0 : node.passing;
    }
    // endregion lookup

    // region collect
    /** Up to limit words that start with prefix, in alphabetical order. */
    public List<String> wordsWithPrefix(String prefix, int limit) {
        List<String> out = new ArrayList<>();
        Node start = find(prefix);
        if (start == null || limit <= 0) {
            return out;
        }
        // Depth-first with a stack. Children go on in reverse order so the smallest comes off first.
        Deque<Map.Entry<String, Node>> stack = new ArrayDeque<>();
        stack.push(Map.entry(prefix, start));
        while (!stack.isEmpty() && out.size() < limit) {
            Map.Entry<String, Node> top = stack.pop();
            Node node = top.getValue();
            if (node.endsWord) {
                out.add(top.getKey());                 // a shorter word sorts before its extensions
            }
            for (Map.Entry<Character, Node> child : node.children.descendingMap().entrySet()) {
                stack.push(Map.entry(top.getKey() + child.getKey(), child.getValue()));
            }
        }
        return out;
    }
    // endregion collect

    // region remove
    /** Removes a word and any nodes left with no word through them. Returns false if it was not there. */
    public boolean remove(String word) {
        if (!contains(word)) {
            return false;
        }
        Node node = root;
        node.passing--;
        for (int i = 0; i < word.length(); i++) {
            Node child = node.children.get(word.charAt(i));
            if (--child.passing == 0) {
                node.children.remove(word.charAt(i));  // nothing else uses this branch: cut it off
                return true;
            }
            node = child;
        }
        node.endsWord = false;
        return true;
    }
    // endregion remove
}
