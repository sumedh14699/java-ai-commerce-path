package dev.commercepath.commerce.agentic;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.agentic.MandateRules.Checkout;
import dev.commercepath.commerce.agentic.MandateRules.Decision;
import dev.commercepath.commerce.agentic.MandateRules.Decision.Approved;
import dev.commercepath.commerce.agentic.MandateRules.Decision.Refused;
import dev.commercepath.commerce.agentic.MandateRules.Mandate;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Temporary: a learner's answer to the revoke exercise, to check that the finish line can be reached. */
@Testcontainers(disabledWithoutDocker = true)
class ExerciseDryRunAgenticTest {

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");

    final AgentCheckout shop = AgenticDb.freshShop();
    final JdbcTemplate jdbc = AgenticDb.jdbc();
    final TransactionTemplate tx = AgenticDb.tx();

    ExerciseDryRunAgenticTest() {
        jdbc.execute("ALTER TABLE mandates ADD COLUMN IF NOT EXISTS revoked_at timestamptz");
    }

    static Mandate mandate(String id) {
        return new Mandate(id, "shopper-7", "agent-a", 5_000_00, 4_000_00,
                Set.of("running-shoes", "socks"), NOON.plus(Duration.ofHours(2)));
    }

    /** The learner's revoke: an UPDATE, so it takes the same row lock as complete. */
    boolean revoke(String mandateId, String shopperId, Instant at) {
        return jdbc.update("""
                UPDATE mandates SET revoked_at = ?
                WHERE id = ? AND shopper_id = ? AND revoked_at IS NULL""",
                OffsetDateTime.ofInstant(at, ZoneOffset.UTC), mandateId, shopperId) == 1;
    }

    /** The learner's change to complete: a revoked mandate buys nothing new. */
    Decision complete(String checkoutId, String mandateId, String agentId, Instant now) {
        return tx.execute(status -> {
            List<Map<String, Object>> row = jdbc.queryForList(
                    "SELECT revoked_at, used_for FROM mandates WHERE id = ? FOR UPDATE", mandateId);
            if (!row.isEmpty() && row.getFirst().get("revoked_at") != null
                    && !checkoutId.equals(row.getFirst().get("used_for"))) {
                return new Refused("the shopper revoked this mandate");
            }
            return shop.complete(checkoutId, mandateId, agentId, now);
        });
    }

    @Test
    void finishLine() {
        shop.grant(mandate("M-1"));
        Checkout shoes = shop.quote("agent-a", Map.of("TR2-BLK-9", 1));
        assertThat(complete(shoes.id(), "M-1", "agent-a", NOON)).isInstanceOf(Approved.class);

        // 1. only the shopper who gave it, and only once
        assertThat(revoke("M-1", "shopper-9", NOON.plusSeconds(60))).isFalse();
        assertThat(revoke("M-1", "shopper-7", NOON.plusSeconds(60))).isTrue();
        assertThat(revoke("M-1", "shopper-7", NOON.plusSeconds(61))).isFalse();

        // 3. what it bought stays bought, and a retry gets the same answer
        assertThat(complete(shoes.id(), "M-1", "agent-a", NOON.plusSeconds(90))).isInstanceOf(Approved.class);
        assertThat(AgenticDb.orders()).containsExactly("AG-C-1 349900");

        // 2. a revoked mandate buys nothing new
        shop.grant(mandate("M-2"));
        Checkout socks = shop.quote("agent-a", Map.of("SOCK-3", 1));
        assertThat(revoke("M-2", "shopper-7", NOON.plusSeconds(120))).isTrue();
        assertThat(complete(socks.id(), "M-2", "agent-a", NOON.plusSeconds(121)))
                .isEqualTo(new Refused("the shopper revoked this mandate"));
        assertThat(AgenticDb.orders()).hasSize(1);
    }
}
