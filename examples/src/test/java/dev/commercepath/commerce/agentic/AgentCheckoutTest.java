package dev.commercepath.commerce.agentic;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.agentic.MandateRules.Checkout;
import dev.commercepath.commerce.agentic.MandateRules.Decision;
import dev.commercepath.commerce.agentic.MandateRules.Decision.Approved;
import dev.commercepath.commerce.agentic.MandateRules.Decision.NeedsShopper;
import dev.commercepath.commerce.agentic.MandateRules.Decision.Refused;
import dev.commercepath.commerce.agentic.MandateRules.Mandate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class AgentCheckoutTest {

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");

    final AgentCheckout shop = AgenticDb.freshShop();

    static Mandate mandate(String id) {
        return new Mandate(id, "shopper-7", "agent-a", 5_000_00, 4_000_00,
                Set.of("running-shoes", "socks"), NOON.plus(Duration.ofHours(2)));
    }

    @BeforeEach
    void shopperSetsUpAMandate() {
        shop.grant(mandate("M-1"));
    }

    // region buy
    @Test
    void oneMandateBuysOneCheckoutOnce() {
        Checkout shoes = shop.quote("agent-a", Map.of("TR2-BLK-9", 1));
        assertThat(shoes.totalPaise()).isEqualTo(3_499_00);

        assertThat(shop.complete(shoes.id(), "M-1", "agent-a", NOON)).isEqualTo(new Approved("C-1", 3_499_00));
        // the reply was lost, so the agent asks again
        assertThat(shop.complete(shoes.id(), "M-1", "agent-a", NOON.plusSeconds(5)))
                .isEqualTo(new Approved("C-1", 3_499_00));
        assertThat(AgenticDb.orders()).containsExactly("AG-C-1 349900");

        Checkout socks = shop.quote("agent-a", Map.of("SOCK-3", 1));
        assertThat(shop.complete(socks.id(), "M-1", "agent-a", NOON.plusSeconds(9)))
                .isEqualTo(new Refused("this mandate already bought C-1"));
    }
    // endregion buy

    // region ask
    @Test
    void aboveTheAskAmountTheShopperApprovesThatCheckout() {
        Checkout bigger = shop.quote("agent-a", Map.of("TR2-BLK-9", 1, "SOCK-3", 2));
        assertThat(shop.complete(bigger.id(), "M-1", "agent-a", NOON)).isInstanceOf(NeedsShopper.class);

        // another person's yes does not count
        shop.approveByShopper(bigger.id(), "shopper-9", NOON.plusSeconds(20));
        assertThat(shop.complete(bigger.id(), "M-1", "agent-a", NOON.plusSeconds(21)))
                .isInstanceOf(NeedsShopper.class);

        // the shop shows C-1 in its own app, and the shopper taps yes
        shop.approveByShopper(bigger.id(), "shopper-7", NOON.plusSeconds(30));
        assertThat(shop.complete(bigger.id(), "M-1", "agent-a", NOON.plusSeconds(31)))
                .isEqualTo(new Approved("C-1", 4_497_00));
    }

    @Test
    void aYesIsForOneCheckoutNotForTheConversation() {
        Checkout seen = shop.quote("agent-a", Map.of("TR2-BLK-9", 1, "SOCK-3", 2));
        shop.approveByShopper(seen.id(), "shopper-7", NOON);

        // the agent adds a third pair of socks: a checkout the shopper never saw
        Checkout changed = shop.quote("agent-a", Map.of("TR2-BLK-9", 1, "SOCK-3", 3));
        assertThat(shop.complete(changed.id(), "M-1", "agent-a", NOON.plusSeconds(5)))
                .isInstanceOf(NeedsShopper.class);
        assertThat(AgenticDb.orders()).isEmpty();
    }
    // endregion ask

    // region price-moved
    @Test
    void aPriceChangeAfterTheQuoteMeansQuotingAgain() {
        Checkout quoted = shop.quote("agent-a", Map.of("TR2-BLK-9", 1));
        AgenticDb.jdbc().update("UPDATE shop_prices SET unit_price_paise = 399900 WHERE sku = 'TR2-BLK-9'");

        assertThat(shop.complete(quoted.id(), "M-1", "agent-a", NOON))
                .isEqualTo(new Refused("the price of TR2-BLK-9 changed since C-1: quote again"));

        Checkout again = shop.quote("agent-a", Map.of("TR2-BLK-9", 1));
        assertThat(shop.complete(again.id(), "M-1", "agent-a", NOON.plusSeconds(5)))
                .isEqualTo(new Approved("C-2", 3_999_00));
    }
    // endregion price-moved

    // region race
    @Test
    void twoCheckoutsAtOnceOnOneMandateBuyOnlyOne() throws Exception {
        for (int round = 1; round <= 10; round++) {
            String mandateId = "M-R" + round;
            shop.grant(mandate(mandateId));
            Checkout shoes = shop.quote("agent-a", Map.of("TR2-BLK-9", 1));
            Checkout socks = shop.quote("agent-a", Map.of("SOCK-3", 2));
            CyclicBarrier together = new CyclicBarrier(2);
            List<Future<Decision>> answers = new ArrayList<>();
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                for (Checkout c : List.of(shoes, socks)) {
                    answers.add(pool.submit(() -> {
                        together.await();
                        return shop.complete(c.id(), mandateId, "agent-a", NOON);
                    }));
                }
            }
            List<Decision> decided = new ArrayList<>();
            for (Future<Decision> answer : answers) {
                decided.add(answer.get());
            }
            assertThat(decided).filteredOn(d -> d instanceof Approved).hasSize(1);
            assertThat(decided).filteredOn(d -> d instanceof Refused).hasSize(1);
        }
        assertThat(AgenticDb.orders()).hasSize(10);
    }
    // endregion race
}
