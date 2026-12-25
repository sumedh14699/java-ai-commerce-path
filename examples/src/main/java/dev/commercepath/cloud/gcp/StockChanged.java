package dev.commercepath.cloud.gcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// region event
/**
 * A stock level after a change, as the stock service publishes it.
 * version is the stock row's version number. It goes up by one with
 * every change, so a reader can tell an old event from a new one.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StockChanged(String sku, int available, long version) {

    public StockChanged {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("sku is missing");
        }
        if (available < 0) {
            throw new IllegalArgumentException("available is negative");
        }
        if (version < 1) {
            throw new IllegalArgumentException("version is missing");
        }
    }
}
// endregion event
