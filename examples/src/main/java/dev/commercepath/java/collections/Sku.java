package dev.commercepath.java.collections;

import java.util.Locale;
import java.util.Objects;

// region sku
/**
 * A stock keeping unit code, normalised once so that " ab-12 " and "AB-12" are the same key.
 * A record gives equals and hashCode from its components, and it is immutable, so it is a
 * safe map key.
 */
public record Sku(String code) {

    public Sku {
        Objects.requireNonNull(code, "code");
        code = code.strip().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            throw new IllegalArgumentException("SKU code must not be blank");
        }
    }

    public static Sku of(String code) {
        return new Sku(code);
    }
}
// endregion sku
