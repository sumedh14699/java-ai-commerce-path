package dev.commercepath.java.jvm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Which SKUs in an order are not in the catalogue? The same answer, slow and fast. */
public final class MissingSkus {

    private MissingSkus() {}

    // region slow
    /** List.contains scans the list, so this does about order × catalogue comparisons. */
    public static List<String> slow(List<String> catalogue, List<String> ordered) {
        List<String> missing = new ArrayList<>();
        for (String sku : ordered) {
            if (!catalogue.contains(sku)) {
                missing.add(sku);
            }
        }
        return missing;
    }
    // endregion slow

    // region fast
    /** One pass to build a HashSet, then one lookup per ordered SKU. */
    public static List<String> fast(List<String> catalogue, List<String> ordered) {
        Set<String> known = new HashSet<>(catalogue);
        List<String> missing = new ArrayList<>();
        for (String sku : ordered) {
            if (!known.contains(sku)) {
                missing.add(sku);
            }
        }
        return missing;
    }
    // endregion fast
}
