package dev.commercepath.ai;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A local stand-in for the Messages API. It records each request exactly as a real client sent it, and answers
 * with a fixed text and stop reason, so a test can check what a framework puts on the wire without a key.
 */
public final class FakeAnthropicServer implements AutoCloseable {

    /** One request as it arrived: header names in lower case, the body as sent, and the body parsed. */
    public record Request(String method, String path, Map<String, String> headers, String rawBody, JsonNode body) {

        public String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpServer server;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private volatile List<Map<String, Object>> replyContent = List.of(textBlock("{}"));
    private volatile String stopReason = "end_turn";

    private FakeAnthropicServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            Map<String, String> headers = new TreeMap<>();
            exchange.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(Locale.ROOT), String.join(",", v)));
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), headers,
                    body, JSON.readTree(body)));
            byte[] reply = JSON.writeValueAsBytes(Map.of(
                    "id", "msg_test",
                    "type", "message",
                    "role", "assistant",
                    "model", Claude.MODEL,
                    "content", replyContent,
                    "stop_reason", stopReason,
                    "usage", Map.of("input_tokens", 900, "output_tokens", 60)));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });
        server.start();
    }

    public static FakeAnthropicServer start() {
        return new FakeAnthropicServer();
    }

    public FakeAnthropicServer answering(String text, String stopReason) {
        this.replyContent = List.of(textBlock(text));
        this.stopReason = stopReason;
        return this;
    }

    /**
     * Answers as Claude Opus 5.6 does by default: a thinking block first, with empty text and a signature, then
     * the text. A null text means the thinking used up the whole answer and no text block follows.
     */
    public FakeAnthropicServer answeringAfterThinking(String text, String stopReason) {
        Map<String, Object> thinking = Map.of("type", "thinking", "thinking", "", "signature", "sig-test");
        this.replyContent = text == null ? List.of(thinking) : List.of(thinking, textBlock(text));
        this.stopReason = stopReason;
        return this;
    }

    private static Map<String, Object> textBlock(String text) {
        return Map.of("type", "text", "text", text);
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public Request onlyRequest() {
        if (requests.size() != 1) {
            throw new AssertionError("Expected one request, got " + requests.size());
        }
        return requests.get(0);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
