package dev.commercepath.dsa.twopointers;

import java.util.ArrayList;
import java.util.List;

/**
 * Merges two price lists that are both sorted by SKU, such as the base price list
 * and a promotion price list exported from two systems. One pass, O(a + b), with
 * no map and no sorting: the same idea as the merge step of merge sort.
 */
public final class PriceListMerger {

    /** A price in paise (1 rupee = 100 paise). */
    public record PriceEntry(String sku, long pricePaise) {
    }

    private PriceListMerger() {
    }

    // region merge
    /** One entry per SKU, in SKU order. When both lists price a SKU, the lower price wins. */
    public static List<PriceEntry> lowestPrices(List<PriceEntry> base, List<PriceEntry> promo) {
        requireSorted(base, "base");
        requireSorted(promo, "promo");
        List<PriceEntry> merged = new ArrayList<>(base.size() + promo.size());
        int i = 0;
        int j = 0;
        while (i < base.size() && j < promo.size()) {
            PriceEntry a = base.get(i);
            PriceEntry b = promo.get(j);
            int order = a.sku().compareTo(b.sku());
            if (order < 0) {             // SKU only in base
                merged.add(a);
                i++;
            } else if (order > 0) {      // SKU only in promo
                merged.add(b);
                j++;
            } else {                     // in both: keep the cheaper, move both pointers
                merged.add(a.pricePaise() <= b.pricePaise() ? a : b);
                i++;
                j++;
            }
        }
        merged.addAll(base.subList(i, base.size()));     // whatever is left in one list
        merged.addAll(promo.subList(j, promo.size()));
        return merged;
    }
    // endregion merge

    /** The merge silently gives wrong answers on unsorted input, so check first: O(n). */
    private static void requireSorted(List<PriceEntry> list, String name) {
        for (int k = 1; k < list.size(); k++) {
            if (list.get(k - 1).sku().compareTo(list.get(k).sku()) >= 0) {
                throw new IllegalArgumentException(name + " must be sorted by SKU with no repeats, but "
                        + list.get(k - 1).sku() + " comes before " + list.get(k).sku());
            }
        }
    }
}
