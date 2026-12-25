package dev.commercepath.capstone.deploy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** A stand-in for a new revision of the shop, on a loopback port, with answers each test sets. */
final class ShopStub implements AutoCloseable {

    /** How many /startup calls answer 503 before it answers 200; -1 for never ready. */
    volatile int notReadyFor = 0;
    volatile Duration startupDelay = Duration.ZERO;
    volatile int stockStatus = 200;
    volatile String stockBody = "{\"sku\":\"RUN-9\",\"size\":\"9\",\"available\":3}";
    volatile Duration stockDelay = Duration.ZERO;
    volatile int confirmStatus = 401;

    final AtomicInteger startupCalls = new AtomicInteger();
    final List<String> requests = new CopyOnWriteArrayList<>();
    final List<String> confirmAuthorization = new CopyOnWriteArrayList<>();

    private final HttpServer server;
    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    ShopStub() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            try (exchange) {
                handle(exchange);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.setExecutor(threads);
        server.start();
    }

    URI url() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    private void handle(HttpExchange exchange) throws IOException, InterruptedException {
        String method = exchange.getRequestMethod();
        String target = exchange.getRequestURI().toString();
        requests.add(method + " " + target);
        if (method.equals("GET") && target.equals("/startup")) {
            int call = startupCalls.incrementAndGet();
            boolean ready = notReadyFor >= 0 && call > notReadyFor;
            Thread.sleep(startupDelay);
            reply(exchange, ready ? 200 : 503, "");
        } else if (method.equals("GET") && target.startsWith("/products/")) {
            Thread.sleep(stockDelay);
            reply(exchange, stockStatus, stockBody);
        } else if (method.equals("POST") && target.matches("/checkouts/[^/]+/confirm")) {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            confirmAuthorization.add(auth == null ? "none" : auth);
            reply(exchange, confirmStatus, "");
        } else {
            reply(exchange, 404, "");
        }
    }

    private static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    @Override
    public void close() {
        server.stop(0);
        threads.shutdownNow();
    }
}
