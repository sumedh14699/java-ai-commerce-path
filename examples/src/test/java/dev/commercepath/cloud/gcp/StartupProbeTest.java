package dev.commercepath.cloud.gcp;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

class StartupProbeTest {

    // region probe-test
    @Test
    void theHttpProbeWaitsForStartupWorkThatTheTcpProbeDoesNot()
            throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Integer> port = new CompletableFuture<>();
        SpringApplication app = StockEventsApp.application();
        // Startup work, such as loading the index, that the test holds.
        app.addInitializers(ctx -> ((GenericApplicationContext) ctx)
                .registerBean("loadIndex", ApplicationRunner.class,
                        () -> args -> release.await()));
        app.addListeners((ApplicationListener<WebServerInitializedEvent>)
                started -> port.complete(started.getWebServer().getPort()));
        CompletableFuture<ConfigurableApplicationContext> running =
                CompletableFuture.supplyAsync(() -> app.run("--PORT=0"));
        try {
            int p = port.get(30, SECONDS);

            // Cloud Run's default probe only opens a TCP connection.
            try (Socket tcpProbe = new Socket("127.0.0.1", p)) {
                assertThat(tcpProbe.isConnected()).isTrue();
            }
            // Real requests are served already, before startup is done.
            assertThat(Push.post(p, "/pubsub/stock",
                    Push.envelope(Push.event("TR-2", 4, 1), "m-1")))
                    .isEqualTo(204);
            assertThat(Push.get(p, "/startup")).isEqualTo(503);

            release.countDown();
            try (ConfigurableApplicationContext ctx =
                    running.get(30, SECONDS)) {
                assertThat(ctx.isRunning()).isTrue();
                assertThat(Push.get(p, "/startup")).isEqualTo(200);
            }
        } finally {
            release.countDown();
        }
    }
    // endregion probe-test
}
