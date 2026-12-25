package dev.commercepath.capstone.deploy;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a new revision at its tag URL before it gets any traffic. It makes no model call and changes nothing: it
 * waits for readiness, reads one stock level, and makes sure an order cannot be confirmed without a token.
 */
public final class SmokeCheck {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration PER_REQUEST = Duration.ofSeconds(10);

    private final HttpClient http;
    private final Duration pause;

    /** pause: how long to wait between readiness checks. */
    public SmokeCheck(HttpClient http, Duration pause) {
        this.http = http;
        this.pause = pause;
    }

    // region run
    /** Every failure found; an empty list means the revision may get traffic. */
    public List<String> run(URI tagUrl, String sku, String size,
            Duration deadline) throws InterruptedException {
        Instant end = Instant.now().plus(deadline);
        List<String> failures = new ArrayList<>();

        // 1. A cold start can take a while: ask until ready or out of time.
        boolean ready = false;
        String last = "no reply in time";
        while (!ready && Instant.now().isBefore(end)) {
            HttpResponse<String> probe = send(
                    HttpRequest.newBuilder(tagUrl.resolve("/startup")), end);
            ready = probe != null && probe.statusCode() == 200;
            if (probe != null) {
                last = describe(probe); // not a request the deadline cut short
            }
            if (!ready) {
                Thread.sleep(pause);
            }
        }
        if (!ready) {
            failures.add("not ready within " + deadline + ", last: " + last);
            return failures; // the other checks would only fail too
        }

        // 2. The database answers, with a stock level that makes sense.
        String path = "/products/" + encode(sku) + "/stock?size=" + encode(size);
        HttpResponse<String> stock = send(
                HttpRequest.newBuilder(tagUrl.resolve(path)).GET(), end);
        if (stock == null || stock.statusCode() != 200) {
            failures.add("stock: expected 200, got " + describe(stock));
        } else if (!wholeNumberAtLeastZero(stock.body(), "available")) {
            failures.add("stock: no whole number 'available' >= 0 in "
                    + "the reply");
        }

        // 3. Confirming needs the customer's token. A checkout id that
        // cannot exist means a broken rule still orders nothing.
        URI confirm = tagUrl.resolve(
                "/checkouts/" + UUID.randomUUID() + "/confirm");
        HttpResponse<String> refused = send(HttpRequest.newBuilder(confirm)
                .POST(HttpRequest.BodyPublishers.noBody()), end);
        int code = refused == null ? -1 : refused.statusCode();
        if (code != 401) {
            failures.add("confirm without a token: expected 401, got "
                    + describe(refused) + hint(code));
        }
        return failures;
    }
    // endregion run

    // region hints
    private static String hint(int code) {
        return switch (code) {
            case 200, 201 -> ": it accepted a request with no token";
            case 403 -> ": a token check or CSRF rule is misconfigured";
            case 404 -> ": the route is missing, or it runs without a token";
            default -> "";
        };
    }
    // endregion hints

    public static void main(String[] args) throws InterruptedException {
        if (args.length != 3) {
            System.err.println("usage: SmokeCheck <tag URL> <sku> <size>");
            System.exit(2);
        }
        try (HttpClient http = HttpClient.newHttpClient()) {
            List<String> failures = new SmokeCheck(http, Duration.ofSeconds(3))
                    .run(URI.create(args[0]), args[1], args[2], Duration.ofMinutes(3));
            failures.forEach(f -> System.err.println("Smoke check failed: " + f));
            System.exit(failures.isEmpty() ? 0 : 1);
        }
    }

    /** Sends with a timeout that never passes the deadline; null if it fails or times out. */
    private HttpResponse<String> send(HttpRequest.Builder request, Instant end) throws InterruptedException {
        Duration left = Duration.between(Instant.now(), end);
        if (left.isNegative() || left.isZero()) {
            return null;
        }
        Duration timeout = left.compareTo(PER_REQUEST) < 0 ? left : PER_REQUEST;
        try {
            return http.send(request.timeout(timeout).build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException failedOrTimedOut) {
            return null;
        }
    }

    private static String describe(HttpResponse<String> response) {
        return response == null ? "no reply in time" : String.valueOf(response.statusCode());
    }

    private static boolean wholeNumberAtLeastZero(String body, String field) {
        try {
            JsonNode value = JSON.readTree(body).get(field);
            return value != null && value.isIntegralNumber() && value.asLong() >= 0;
        } catch (JacksonException notJson) {
            return false;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
