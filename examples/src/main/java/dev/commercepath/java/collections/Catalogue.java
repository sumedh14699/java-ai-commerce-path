package dev.commercepath.java.collections;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * An in-memory product catalogue: constant-time lookup by SKU, plus a sorted category view.
 * Built once and then read by many threads, so it is immutable after construction.
 */
public final class Catalogue {

    private final Map<Sku, Product> bySku;

    private Catalogue(Map<Sku, Product> bySku) {
        this.bySku = bySku;
    }

    // region build
    /** Index products by SKU. Rejects duplicate SKUs instead of silently keeping the last one. */
    public static Catalogue of(Collection<Product> products) {
        // Sized for the expected count, so the table never has to grow while we fill it.
        Map<Sku, Product> index = HashMap.newHashMap(products.size());
        for (Product product : products) {
            Product previous = index.putIfAbsent(product.sku(), product);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate SKU " + product.sku().code()
                        + ": '" + previous.name() + "' and '" + product.name() + "'");
            }
        }
        return new Catalogue(Collections.unmodifiableMap(index));
    }
    // endregion build

    // region lookup
    public Optional<Product> find(Sku sku) {
        return Optional.ofNullable(bySku.get(sku));
    }

    /** The products for some SKUs, in the order asked for. Unknown SKUs are skipped. */
    public List<Product> findAll(List<Sku> skus) {
        List<Product> found = new ArrayList<>(skus.size());
        for (Sku sku : skus) {
            Product product = bySku.get(sku);  // O(1) on average, not a scan of the catalogue
            if (product != null) {
                found.add(product);
            }
        }
        return found;
    }
    // endregion lookup

    // region categories
    /** Products grouped by category, with categories in alphabetical order. */
    public SortedMap<String, List<Product>> byCategory() {
        SortedMap<String, List<Product>> groups = new TreeMap<>();
        for (Product product : bySku.values()) {
            groups.computeIfAbsent(product.category(), c -> new ArrayList<>()).add(product);
        }
        groups.values().forEach(list -> list.sort((a, b) -> a.sku().code().compareTo(b.sku().code())));
        return groups;
    }
    // endregion categories

    public int size() {
        return bySku.size();
    }
}
