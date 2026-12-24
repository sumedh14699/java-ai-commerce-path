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
     * Without the read timeout, the JDK client waits for an answer forever. The connect timeout limits only the
     * opening of a new connection, not a request on a connection that is already open.
     */
    public static RestClient restClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(readTimeout);   // becomes the JDK request timeout: see the tests for what it covers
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
