package dev.commercepath.cloud.gcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

class StockEventsControllerTest {

    static ConfigurableApplicationContext ctx;
    static int port;
    static InMemoryStockIndex index;

    @BeforeAll
    static void start() {
        ctx = StockEventsApp.application().run("--PORT=0");
        port = ((WebServerApplicationContext) ctx).getWebServer().getPort();
        index = ctx.getBean(InMemoryStockIndex.class);
    }

    @AfterAll
    static void stop() {
        ctx.close();
    }

    static int push(String eventJson, String messageId) {
        return Push.post(port, "/pubsub/stock", Push.envelope(eventJson, messageId));
    }

    static long storedVersion(String sku) {
        return index.level(sku).orElseThrow().version();
    }

    // region push-test
    @Test
    void aNewLevelIsStoredAndAcked() {
        assertThat(push(Push.event("RG-5", 3, 7), "m-1")).isEqualTo(204);
        assertThat(index.level("RG-5")).hasValueSatisfying(
                level -> assertThat(level.available()).isEqualTo(3));
    }

    @Test
    void aRepeatIsAckedAndChangesNothing() {
        String event = Push.event("SP-1", 5, 2);
        assertThat(push(event, "m-2")).isEqualTo(204);
        assertThat(push(event, "m-2")).isEqualTo(204);  // redelivered
        // A publisher retry: the same event under a new message ID.
        assertThat(push(event, "m-9")).isEqualTo(204);
        assertThat(storedVersion("SP-1")).isEqualTo(2);
    }

    @Test
    void anOlderEventThatArrivesLateIsSkipped() {
        assertThat(push(Push.event("CW-1", 0, 12), "m-3")).isEqualTo(204);
        assertThat(push(Push.event("CW-1", 6, 11), "m-4")).isEqualTo(204);
        assertThat(index.level("CW-1")).hasValueSatisfying(
                level -> assertThat(level.available()).isZero());
    }

    @Test
    void anUnreadableMessageIsNackedForTheDeadLetterTopic() {
        assertThat(push("not json", "m-5")).isEqualTo(400);
        assertThat(push("{\"sku\":\"TR-2\",\"available\":2}", "m-6"))
                .isEqualTo(400);                       // no version
        String noData = "{\"message\":{\"messageId\":\"m-7\"}}";
        assertThat(Push.post(port, "/pubsub/stock", noData)).isEqualTo(400);
    }

    @Test
    void aDownIndexIsNackedSoTheMessageComesBack() {
        StockEventsController controller = new StockEventsController(change -> {
            throw new StockIndex.Unavailable("search store timed out");
        });
        String body = Push.envelope(Push.event("KS-3", 9, 4), "m-8");
        assertThat(controller.receive(body).getStatusCode().value())
                .isEqualTo(503);
    }
    // endregion push-test

    @Test
    void dataThatIsNotBase64IsUnreadableToo() {
        String body = Push.envelope("x", "m-10").replace(
                Base64.getEncoder().encodeToString("x".getBytes()), "%%%");
        assertThat(Push.post(port, "/pubsub/stock", body)).isEqualTo(400);
    }
}
