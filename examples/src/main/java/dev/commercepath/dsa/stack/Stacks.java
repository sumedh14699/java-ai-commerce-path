package dev.commercepath.dsa.stack;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Stack templates. A stack gives back the most recent thing still waiting, which
 * is exactly what nesting needs: the innermost open bracket must close first.
 * Use {@link ArrayDeque} as the stack, not the old synchronized {@code java.util.Stack}.
 */
public final class Stacks {

    private Stacks() {
    }

    // region brackets
    /** O(n): true when every bracket closes the most recent unclosed opener of the same kind. */
    public static boolean isBalanced(String text) {
        Deque<Character> open = new ArrayDeque<>();
        for (char c : text.toCharArray()) {
            switch (c) {
                case '(', '[', '{' -> open.push(c);
                case ')', ']', '}' -> {
                    // pop() returns a Character and openerFor a char, so != compares values, not references.
                    if (open.isEmpty() || open.pop() != openerFor(c)) {
                        return false;   // a closer with nothing open, or the wrong kind
                    }
                }
                default -> {
                    // any other character is ignored
                }
            }
        }
        return open.isEmpty();          // anything left open is unbalanced
    }

    private static char openerFor(char closer) {
        return switch (closer) {
            case ')' -> '(';
            case ']' -> '[';
            default -> '{';
        };
    }
    // endregion brackets

    // region brute-force
    /** O(n^2): for each day, scan forward for a higher price. 0 when none comes. */
    public static int[] daysUntilHigherBruteForce(int[] prices) {
        int[] wait = new int[prices.length];
        for (int i = 0; i < prices.length; i++) {
            for (int j = i + 1; j < prices.length; j++) {
                if (prices[j] > prices[i]) {
                    wait[i] = j - i;
                    break;
                }
            }
        }
        return wait;
    }
    // endregion brute-force

    // region monotonic
    /**
     * O(n): a monotonic stack. It holds the days still waiting for a higher price, and their
     * prices never increase from bottom to top. A new day answers every waiting day with a
     * lower price, popping them, then waits itself. Each day is pushed once and popped once.
     */
    public static int[] daysUntilHigher(int[] prices) {
        int[] wait = new int[prices.length];
        Deque<Integer> waiting = new ArrayDeque<>();   // indices
        for (int day = 0; day < prices.length; day++) {
            while (!waiting.isEmpty() && prices[waiting.peek()] < prices[day]) {
                int earlier = waiting.pop();
                wait[earlier] = day - earlier;
            }
            waiting.push(day);
        }
        return wait;                                    // days left on the stack stay 0
    }
    // endregion monotonic

    // region largest-rectangle
    /**
     * O(n): the largest rectangle under a bar chart whose bars are 1 wide.
     * The stack holds bars of strictly rising height. A bar is popped when a
     * bar no taller arrives; that bar is its right edge, and the bar under it
     * on the stack is its left edge. Every bar between was at least as tall.
     */
    public static long largestRectangle(int[] heights) {
        for (int height : heights) {
            if (height < 0) {
                throw new IllegalArgumentException("negative height");
            }
        }
        Deque<Integer> rising = new ArrayDeque<>();     // indices
        long best = 0;
        for (int right = 0; right <= heights.length; right++) {
            // A height of 0 after the last bar pops everything left.
            int height = right < heights.length ? heights[right] : 0;
            while (!rising.isEmpty() && heights[rising.peek()] >= height) {
                int bar = rising.pop();
                int left = rising.isEmpty() ? -1 : rising.peek();
                long width = right - left - 1;
                best = Math.max(best, width * heights[bar]);
            }
            rising.push(right);
        }
        return best;
    }
    // endregion largest-rectangle
}
