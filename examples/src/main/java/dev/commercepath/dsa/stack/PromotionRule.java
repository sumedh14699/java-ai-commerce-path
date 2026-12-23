package dev.commercepath.dsa.stack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Evaluates nested promotion rules such as {@code AND(MEMBER, OR(COUPON, FIRST_ORDER))}
 * against the facts that are true for a cart. A stack holds one frame per open
 * operator; the closing bracket pops the frame and hands its result to the frame
 * below, so nesting of any depth needs no recursion.
 *
 * <p>Grammar: {@code rule := FACT | AND(rule, ...) | OR(rule, ...) | NOT(rule)}, where a
 * FACT is upper-case letters, digits and underscores.
 */
public final class PromotionRule {

    private static final Pattern TOKEN = Pattern.compile("\\s*(AND\\(|OR\\(|NOT\\(|\\)|,|[A-Z][A-Z0-9_]*)");

    private PromotionRule() {
    }

    private record Frame(String op, List<Boolean> values) {
    }

    // region evaluate
    public static boolean evaluate(String rule, Set<String> facts) {
        Deque<Frame> stack = new ArrayDeque<>();
        Boolean result = null;
        String previous = "";                         // the token before this one
        for (String token : tokens(rule)) {
            switch (token) {
                case "AND(", "OR(", "NOT(" -> {
                    if (result != null) {
                        throw new IllegalArgumentException("Text after the end of the rule: " + token);
                    }
                    requireSeparatorBefore(token, previous, stack);
                    stack.push(new Frame(token.substring(0, token.length() - 1), new ArrayList<>()));
                }
                case "," -> {
                    if (stack.isEmpty()) {
                        throw new IllegalArgumentException("A comma outside any operator");
                    }
                    if (previous.endsWith("(") || previous.equals(",")) {
                        throw new IllegalArgumentException("A comma must follow a rule");
                    }
                }
                case ")" -> {
                    if (stack.isEmpty()) {
                        throw new IllegalArgumentException("A ')' with nothing open");
                    }
                    if (previous.equals(",")) {
                        throw new IllegalArgumentException("A ')' right after a comma");
                    }
                    Frame done = stack.pop();
                    boolean value = combine(done);
                    if (stack.isEmpty()) {
                        result = value;               // the outermost operator closed
                    } else {
                        stack.peek().values().add(value);
                    }
                }
                default -> {                          // a fact
                    boolean value = facts.contains(token);
                    if (stack.isEmpty()) {
                        if (result != null) {
                            throw new IllegalArgumentException("Text after the end of the rule: " + token);
                        }
                        result = value;               // the whole rule is one fact
                    } else {
                        requireSeparatorBefore(token, previous, stack);
                        stack.peek().values().add(value);
                    }
                }
            }
            previous = token;
        }
        if (!stack.isEmpty()) {
            throw new IllegalArgumentException(stack.size() + " operator(s) not closed");
        }
        if (result == null) {
            throw new IllegalArgumentException("Empty rule");
        }
        return result;
    }
    // endregion evaluate

    /** Inside an operator, a rule must come straight after the opening bracket or a comma. */
    private static void requireSeparatorBefore(String token, String previous, Deque<Frame> stack) {
        if (!stack.isEmpty() && !previous.endsWith("(") && !previous.equals(",")) {
            throw new IllegalArgumentException("Expected a comma before " + token);
        }
    }

    private static boolean combine(Frame frame) {
        List<Boolean> v = frame.values();
        return switch (frame.op()) {
            case "AND" -> {
                requireSome(frame);
                yield !v.contains(false);
            }
            case "OR" -> {
                requireSome(frame);
                yield v.contains(true);
            }
            case "NOT" -> {
                if (v.size() != 1) {
                    throw new IllegalArgumentException("NOT takes exactly one rule, got " + v.size());
                }
                yield !v.getFirst();
            }
            default -> throw new IllegalStateException(frame.op());
        };
    }

    private static void requireSome(Frame frame) {
        if (frame.values().isEmpty()) {
            throw new IllegalArgumentException(frame.op() + " needs at least one rule");
        }
    }

    private static List<String> tokens(String rule) {
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(rule);
        int at = 0;
        while (at < rule.length()) {
            if (!m.find(at) || m.start() != at) {
                if (rule.substring(at).isBlank()) {
                    break;
                }
                throw new IllegalArgumentException("Unexpected text at position " + at + ": " + rule.substring(at).strip());
            }
            tokens.add(m.group(1));
            at = m.end();
        }
        return tokens;
    }
}
