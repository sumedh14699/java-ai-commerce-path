package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class OrderPlacementTest {

    OrderPlacement placement = new OrderPlacement(ShopDb.jdbc(), ShopDb.tx());

    @BeforeEach
    void empty() {
        ShopDb.reset();
    }

    // region place-test
    @Test
    void theOrderAndItsEventAreSavedTogether() {
        UUID eventId = placement.place("ord-1", "c-42", 349_900);

        Map<String, Object> event = ShopDb.jdbc().queryForMap("SELECT event_id, order_id, payload, published_at FROM outbox");
        assertThat(event).containsEntry("event_id", eventId).containsEntry("order_id", "ord-1");
        assertThat(event.get("payload")).isEqualTo("{\"orderId\":\"ord-1\",\"customerId\":\"c-42\",\"totalPaise\":349900}");
        assertThat(event.get("published_at")).isNull();   // the relay has not run yet
    }

    @Test
    void whenTheOrderFailsThereIsNoEvent() {
        placement.place("ord-1", "c-42", 349_900);

        assertThatThrownBy(() -> placement.place("ord-1", "c-77", 100_000)).isInstanceOf(DuplicateKeyException.class);
        assertThat(ShopDb.jdbc().queryForObject("SELECT count(*) FROM outbox", Integer.class)).isEqualTo(1);
    }
    // endregion place-test
}
