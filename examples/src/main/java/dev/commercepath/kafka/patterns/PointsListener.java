package dev.commercepath.kafka.patterns;

import java.nio.charset.StandardCharsets;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;

/** Consumes OrderPlaced events and awards points. Failures go to the container's error handler. */
public class PointsListener {

    private final PointsLedger ledger;

    public PointsListener(PointsLedger ledger) {
        this.ledger = ledger;
    }

    // region listener
    @KafkaListener(id = "loyalty-points", topics = "${shop.order-events-topic}", groupId = "${shop.points-group}")
    public void on(OrderPlaced event, @Header(OutboxRelay.EVENT_ID_HEADER) byte[] eventId) {
        if (event.totalPaise() < 0) {
            throw new InvalidOrderEventException("negative total for " + event.orderId());   // retrying cannot fix it
        }
        ledger.award(new String(eventId, StandardCharsets.UTF_8), event);
    }
    // endregion listener
}
