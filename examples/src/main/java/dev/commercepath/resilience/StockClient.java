package dev.commercepath.resilience;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Checkout's client for the stock service. Every call has a time limit. */
public final class StockClient {

    private final RestClient rest;

    public StockClient(RestClient rest) {
        this.rest = rest;
    }

    // region timeouts
    /**
     * Spring enforces the read timeout itself. It starts when the request is sent and covers connecting, the
     * headers and the body. Without it, nothing limits the wait. The connect timeout applies only when a new
     * connection is opened, and fails sooner when the service cannot be reached at all.
     */
    public static RestClient restClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(readTimeout);   // the limit for the whole attempt: see the tests
        return RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
    }
    // endregion timeouts

    public int available(String sku) {
        Integer units = rest.get().uri("/stock/{sku}", sku).retrieve().body(Integer.class);
        return units == null ? 0 : units;
    }

    // region reserve
    /** Safe to retry only because the stock service stores the key and answers a repeat without reserving again. */
    public void reserve(String sku, int quantity, String idempotencyKey) {
        rest.post().uri("/reservations")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sku", sku, "quantity", quantity))
                .retrieve()
                .toBodilessEntity();
    }
    // endregion reserve
}
