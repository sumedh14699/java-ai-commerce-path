package dev.commercepath.commerce.agentic;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * The shop's rules for an agent that wants to buy for a shopper. Plain code, not a model: the same mandate,
 * checkout and time always give the same answer.
 */
public final class MandateRules {

    private MandateRules() {}

    // region model
    /** What a shopper allowed one agent to buy, set up in the shop's own app. */
    public record Mandate(String id, String shopperId, String agentId,
                          long limitPaise, long askAbovePaise,
                          Set<String> categories, Instant expiresAt) {}

    /** One line, priced by the shop. */
    public record Line(String sku, String category, int quantity, long unitPricePaise) {

        public long totalPaise() {
            return Math.multiplyExact(unitPricePaise, quantity);
        }
    }

    /** A cart the shop priced. It never changes: a new cart is a new checkout. */
    public record Checkout(String id, String agentId, List<Line> lines, long totalPaise) {

        public Checkout {
            lines = List.copyOf(lines);
        }
    }

    public sealed interface Decision {

        /** The agent may buy this checkout. */
        record Approved(String checkoutId, long totalPaise) implements Decision {}

        /** Allowed only if the shopper says yes to it in the shop's own app. */
        record NeedsShopper(String why) implements Decision {}

        /** Not allowed under this mandate. */
        record Refused(String rule) implements Decision {}
    }
    // endregion model

    // region check
    public static Decision check(Mandate mandate, Checkout checkout, String agentId,
                                 Instant now) {
        if (!mandate.agentId().equals(agentId) || !checkout.agentId().equals(agentId)) {
            return new Decision.Refused("this agent may not use this mandate");
        }
        if (!now.isBefore(mandate.expiresAt())) {
            return new Decision.Refused("the mandate has expired");
        }
        for (Line line : checkout.lines()) {
            if (!mandate.categories().contains(line.category())) {
                return new Decision.Refused(
                        line.sku() + " is not in a category the shopper allowed");
            }
        }
        if (checkout.totalPaise() > mandate.limitPaise()) {
            return new Decision.Refused("the total is over the mandate's limit");
        }
        if (checkout.totalPaise() > mandate.askAbovePaise()) {
            return new Decision.NeedsShopper(
                    "the total is above what the agent may spend alone");
        }
        return new Decision.Approved(checkout.id(), checkout.totalPaise());
    }
    // endregion check
}
