package dev.commercepath.cloud.gcp;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.ServerSocket;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class StockEventsAppTest {

    /** A request that takes as long as the test wants. */
    @RestController
    static class SlowEndpoint {

        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        @GetMapping("/slow")
        String slow() throws InterruptedException {
            entered.countDown();
            release.await();
            return "done";
        }
    }

    static int port(ConfigurableApplicationContext ctx) {
        return ((WebServerApplicationContext) ctx).getWebServer().getPort();
    }

    static SpringApplication withSlowEndpoint(SlowEndpoint slow) {
        SpringApplication app = StockEventsApp.application();
        app.addInitializers(ctx -> ((GenericApplicationContext) ctx)
                .registerBean(SlowEndpoint.class, () -> slow));
        return app;
    }

    // region port-test
    @Test
    void listensOnThePortCloudRunPutsInPort() throws Exception {
        int free;
        try (ServerSocket socket = new ServerSocket(0)) {
            free = socket.getLocalPort();
        }
        // Cloud Run sets the PORT environment variable; a command-line
        // property reaches the same placeholder.
        try (ConfigurableApplicationContext ctx =
                StockEventsApp.application().run("--PORT=" + free)) {
            assertThat(port(ctx)).isEqualTo(free);
            assertThat(Push.get(free, "/startup")).isEqualTo(200);
        }
    }

    @Test
    void shutsDownWithinCloudRunsTenSeconds() {
        try (ConfigurableApplicationContext ctx =
                StockEventsApp.application().run("--PORT=0")) {
            Duration grace = ctx.getEnvironment().getProperty(
                    "spring.lifecycle.timeout-per-shutdown-phase",
                    Duration.class);
            assertThat(grace).isLessThan(Duration.ofSeconds(10));
        }
    }
    // endregion port-test

    // region shutdown-test
    @Test
    void aRequestInFlightFinishesBeforeTheServiceStops() throws Exception {
        SlowEndpoint slow = new SlowEndpoint();
        ConfigurableApplicationContext ctx =
                withSlowEndpoint(slow).run("--PORT=0");
        try (HttpClient http = HttpClient.newHttpClient()) {
            CompletableFuture<HttpResponse<String>> inFlight = http.sendAsync(
                    HttpRequest.newBuilder(Push.uri(port(ctx), "/slow")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(slow.entered.await(10, SECONDS)).isTrue();

            // On SIGTERM, Spring Boot's shutdown hook closes the context.
            CompletableFuture<Void> stopping =
                    CompletableFuture.runAsync(ctx::close);
            Thread.sleep(500);
            assertThat(stopping).isNotDone(); // it waits for the request

            slow.release.countDown();
            assertThat(inFlight.get(10, SECONDS).body()).isEqualTo("done");
            stopping.get(10, SECONDS);
        } finally {
            slow.release.countDown();
            ctx.close();
        }
    }
    // endregion shutdown-test
}
