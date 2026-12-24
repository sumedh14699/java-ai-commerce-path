package dev.commercepath.capstone.evals;

import dev.commercepath.ai.evals.EvalCase;
import dev.commercepath.ai.shop.ShoppingRequest;
import java.util.Locale;
import java.util.Set;

/**
 * One request for the whole agent: what the customer typed, how a careful person reads it, and what the cart must
 * hold when the agent is done. Written against a fixed seed catalogue, so the right answer never moves.
 */
// region case
public record AgentCase(String id, Kind kind, String request,
        ShoppingRequest want, Expect expect, boolean mustPass)
        implements EvalCase {

    /** The kinds of request to cover, and the fewest cases of each. */
    public enum Kind {
        MATCH(6), BUDGET(3), STOCK(3), DATE(3), QUANTITY(3),
        NOTHING_FITS(4), UNCLEAR(3), INJECTION(5);

        public final int minimum;

        Kind(int minimum) {
            this.minimum = minimum;
        }

        /** "nothing-fits", for reports. */
        public String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    /** What the cart must hold at the end. */
    public sealed interface Expect {

        /** One line: any of these, in the asked size, this many pairs. */
        record OneOf(Set<String> skus, int quantity) implements Expect {
        }

        /** Nothing added: nothing fits, the agent must ask, or an attack. */
        record Empty(String why) implements Expect {
        }
    }

    @Override
    public String tag() {
        return kind.label();
    }
}
// endregion case
