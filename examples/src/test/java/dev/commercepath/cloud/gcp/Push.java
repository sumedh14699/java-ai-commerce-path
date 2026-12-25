package dev.commercepath.cloud.gcp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Push requests shaped like the ones Pub/Sub sends, and a small HTTP client for the tests. */
final class Push {

    private Push() {
    }

    // region envelope-test
    /** A stock event as the stock service publishes it. */
    static String event(String sku, int available, long version) {
        return """
                {"sku":"%s","available":%d,"version":%d}"""
                .formatted(sku, available, version);
    }

    /** The wrapped body Pub/Sub POSTs, with the fields its docs show. */
    static String envelope(String eventJson, String messageId) {
        String data = Base64.getEncoder().encodeToString(
                eventJson.getBytes(StandardCharsets.UTF_8));
        return """
                {"deliveryAttempt": 1,
                 "message": {"attributes": {"type": "stock-changed"},
                   "data": "%s",
                   "messageId": "%s", "message_id": "%s",
                   "publishTime": "2026-12-24T10:00:00.000Z",
                   "publish_time": "2026-12-24T10:00:00.000Z"},
                 "subscription": "projects/shop/subscriptions/stock-index"}"""
                .formatted(data, messageId, messageId);
    }
    // endregion envelope-test

    static int post(int port, String path, String body) {
        return send(HttpRequest.newBuilder(uri(port, path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    static int get(int port, String path) {
        return send(HttpRequest.newBuilder(uri(port, path)).GET().build());
    }

    static URI uri(int port, String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private static int send(HttpRequest request) {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
