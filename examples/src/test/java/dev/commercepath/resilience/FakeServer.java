package dev.commercepath.resilience;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** A service on a loopback port, answering each request on its own thread, and counting requests. */
final class FakeServer implements AutoCloseable {

    final AtomicInteger calls = new AtomicInteger();
    private final HttpServer server;
    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    FakeServer(HttpHandler handler) {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            try (exchange) {
                handler.handle(exchange);
            }
        });
        server.setExecutor(threads);   // one slow request must not hold up the others
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Waits up to 5 seconds for at least this many requests to arrive; a request can still be on its way. */
    void awaitCalls(int expected) {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (calls.get() < expected && System.nanoTime() < deadline) {
            pause(10);
        }
    }

    static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    /**
     * The first HTTP call in a JVM pays for class loading and can take about a second, more on a busy machine.
     * Tests that time calls against a limit make one call first, in @BeforeAll, so that cost cannot use up a timeout.
     */
    static void warmUp() {
        try (FakeServer server = new FakeServer(exchange -> reply(exchange, 200, "1"))) {
            new StockClient(StockClient.restClient(server.url(), Duration.ofSeconds(5), Duration.ofSeconds(5))).available("RUN-9");
        }
    }

    static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        server.stop(0);
        threads.shutdownNow();
    }
}
