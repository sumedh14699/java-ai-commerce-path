package dev.commercepath.commerce.agentic;

import static dev.commercepath.commerce.agentic.MandateRules.check;
import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.agentic.MandateRules.Checkout;
import dev.commercepath.commerce.agentic.MandateRules.Decision.Approved;
import dev.commercepath.commerce.agentic.MandateRules.Decision.NeedsShopper;
import dev.commercepath.commerce.agentic.MandateRules.Decision.Refused;
import dev.commercepath.commerce.agentic.MandateRules.Line;
import dev.commercepath.commerce.agentic.MandateRules.Mandate;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MandateRulesTest {

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final Mandate MANDATE = new Mandate("M-1", "shopper-7", "agent-a", 5_000_00, 4_000_00,
            Set.of("running-shoes", "socks"), NOON.plus(Duration.ofHours(2)));
    static final Line SHOES = new Line("TR2-BLK-9", "running-shoes", 1, 3_499_00);
    static final Line SOCKS = new Line("SOCK-3", "socks", 2, 499_00);
    static final Line WATCH = new Line("GPS-W1", "watches", 1, 9_999_00);

    /** A checkout as the shop would price it. */
    static Checkout checkout(String agentId, Line... lines) {
        long total = List.of(lines).stream().mapToLong(Line::totalPaise).sum();
        return new Checkout("C-1", agentId, List.of(lines), total);
    }

    // region rules
    @Test
    void withinEveryLimitTheAgentMayBuy() {
        assertThat(check(MANDATE, checkout("agent-a", SHOES), "agent-a", NOON))
                .isEqualTo(new Approved("C-1", 3_499_00));
    }

    @Test
    void aboveTheAskAmountOnlyTheShopperCanSayYes() {
        // ₹4,497: under the ₹5,000 limit, over the ₹4,000 the agent may spend alone
        assertThat(check(MANDATE, checkout("agent-a", SHOES, SOCKS), "agent-a", NOON))
                .isEqualTo(new NeedsShopper("the total is above what the agent may spend alone"));
    }

    @Test
    void everythingElseIsRefusedWithTheRuleItBroke() {
        assertThat(check(MANDATE, checkout("agent-b", SHOES), "agent-b", NOON))
                .isEqualTo(new Refused("this agent may not use this mandate"));
        assertThat(check(MANDATE, checkout("agent-a", SHOES), "agent-a", NOON.plus(Duration.ofHours(2))))
                .isEqualTo(new Refused("the mandate has expired"));
        assertThat(check(MANDATE, checkout("agent-a", SHOES, WATCH), "agent-a", NOON))
                .isEqualTo(new Refused("GPS-W1 is not in a category the shopper allowed"));
        Line twoPairs = new Line("TR2-BLK-9", "running-shoes", 2, 3_499_00);
        assertThat(check(MANDATE, checkout("agent-a", twoPairs), "agent-a", NOON))
                .isEqualTo(new Refused("the total is over the mandate's limit"));
    }
    // endregion rules
}
