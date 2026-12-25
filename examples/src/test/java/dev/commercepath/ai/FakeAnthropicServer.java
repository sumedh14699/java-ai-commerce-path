package dev.commercepath.ai;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A local stand-in for the Messages API. It records each request exactly as a real client sent it, and answers
 * with a fixed text and stop reason, so a test can check what a framework puts on the wire without a key. Replies
 * queued with {@link #thenReplying} are sent first, one per request, for conversations with several rounds.
 *
 * <p>Every request is also checked against {@link ApiRules}, the request rules on which the real API returns 400
 * for Claude Opus 5.6. If a request broke one, {@link #close()} fails the test, unless the test has read the
 * problems with {@link #ruleProblems()} to check them itself.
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
    private final Queue<Reply> queued = new ConcurrentLinkedQueue<>();
    /** tool_use id -> signatures of the thinking blocks before it, in each reply sent so far. */
    private final Map<String, List<String>> toolUseThinking = new ConcurrentHashMap<>();
    private final List<String> ruleProblems = new CopyOnWriteArrayList<>();
    private volatile boolean problemsChecked;

    private record Reply(List<Map<String, Object>> content, String stopReason) {
    }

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
            JsonNode json = JSON.readTree(body);
            requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), headers,
                    body, json));
            for (String problem : ApiRules.check(json, toolUseThinking)) {
                ruleProblems.add(problem);
                System.err.println("API-RULE " + problem);
            }
            Reply next = queued.poll();
            remember(next == null ? replyContent : next.content());
            byte[] reply = JSON.writeValueAsBytes(Map.of(
                    "id", "msg_test",
                    "type", "message",
                    "role", "assistant",
                    "model", Claude.MODEL,
                    "content", next == null ? replyContent : next.content(),
                    "stop_reason", next == null ? stopReason : next.stopReason(),
                    "usage", Map.of("input_tokens", 900, "output_tokens", 60)));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });
        server.start();
    }

    private void remember(List<Map<String, Object>> content) {
        List<String> signatures = new ArrayList<>();
        for (Map<String, Object> block : content) {
            if ("thinking".equals(block.get("type"))) {
                signatures.add(String.valueOf(block.get("signature")));
            } else if ("tool_use".equals(block.get("type"))) {
                toolUseThinking.put(String.valueOf(block.get("id")), List.copyOf(signatures));
            }
        }
    }

    /** Requests that broke a rule in {@link ApiRules}, one line each. Reading them stops close() failing on them. */
    public List<String> ruleProblems() {
        problemsChecked = true;
        return List.copyOf(ruleProblems);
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

    /** Queues one reply, made of the given content blocks, for the next request that has no reply yet. */
    public FakeAnthropicServer thenReplying(String stopReason, List<Map<String, Object>> blocks) {
        queued.add(new Reply(List.copyOf(blocks), stopReason));
        return this;
    }

    public static Map<String, Object> textBlock(String text) {
        return Map.of("type", "text", "text", text);
    }

    /** An empty thinking block, as Claude Opus 5.6 sends by default, with a signature the client must send back. */
    public static Map<String, Object> thinkingBlock(String signature) {
        return Map.of("type", "thinking", "thinking", "", "signature", signature);
    }

    public static Map<String, Object> toolUseBlock(String id, String name, Map<String, Object> input) {
        return Map.of("type", "tool_use", "id", id, "name", name, "input", input);
    }

    public List<Request> requests() {
        return List.copyOf(requests);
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
        if (!problemsChecked && !ruleProblems.isEmpty()) {
            throw new AssertionError("A request would get HTTP 400 from the real API: " + ruleProblems);
        }
    }
}
