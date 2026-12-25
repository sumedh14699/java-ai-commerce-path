package dev.commercepath.cloud.gcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Base64;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The push endpoint of a Pub/Sub subscription. The service is deployed with {@code --no-allow-unauthenticated},
 * so Cloud Run checks the push request's token before this code runs.
 */
@RestController
public class StockEventsController {

    private static final Logger log = LoggerFactory.getLogger(StockEventsController.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final StockIndex index;

    public StockEventsController(StockIndex index) {
        this.index = index;
    }

    // region envelope
    /** What Pub/Sub POSTs to a push endpoint: the message, wrapped. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record PushRequest(Message message, String subscription,
            Integer deliveryAttempt) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Message(String data, String messageId,
                Map<String, String> attributes) {
        }
    }

    /** The event inside: data is base64-encoded JSON. */
    static StockChanged read(PushRequest push) {
        if (push.message() == null || push.message().data() == null) {
            throw new IllegalArgumentException("the message has no data");
        }
        byte[] json = Base64.getDecoder().decode(push.message().data());
        return JSON.readValue(json, StockChanged.class);
    }
    // endregion envelope

    // region push
    /** Pub/Sub reads only the status: 102, 200, 201, 202 and 204 ack. */
    @PostMapping("/pubsub/stock")
    public ResponseEntity<Void> receive(@RequestBody String body) {
        PushRequest push;
        StockChanged change;
        try {
            push = JSON.readValue(body, PushRequest.class);
            change = read(push);
        } catch (JacksonException | IllegalArgumentException unreadable) {
            // Any other status is a nack, and the message comes back.
            // It never will be readable: after the attempts set on the
            // subscription, Pub/Sub moves it to the dead-letter topic.
            log.warn("Unreadable stock event: {}", unreadable.getMessage());
            return ResponseEntity.badRequest().build();
        }
        try {
            if (!index.apply(change)) {
                log.info("Skipped {} version {}: old or repeated",
                        change.sku(), change.version());
            }
            return ResponseEntity.noContent().build(); // ack
        } catch (StockIndex.Unavailable down) {
            // Not the message's fault: nack, so it is sent again later.
            log.warn("Index unavailable, attempt {}: {}",
                    push.deliveryAttempt(), down.getMessage());
            return ResponseEntity.status(503).build();
        }
    }
    // endregion push
}
