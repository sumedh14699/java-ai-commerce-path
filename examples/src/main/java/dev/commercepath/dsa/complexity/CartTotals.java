package dev.commercepath.dsa.complexity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Two ways to price a cart against a catalogue. Both give the same total; they
 * differ in how the work grows. With c lines in the cart and m products in the
 * catalogue, the nested loop does up to c * m comparisons, and the indexed
 * version does about m + c steps.
 */
public final class CartTotals {

    /** A product and its price in paise (1 rupee = 100 paise), so no rounding is ever needed. */
    public record Product(String sku, long pricePaise) {
    }

    public record CartLine(String sku, int quantity) {
    }

    private CartTotals() {
    }

    // region nested
    /** O(c * m): for every cart line, scan the catalogue until the SKU is found. */
    public static long totalNested(List<CartLine> cart, List<Product> catalogue) {
        long total = 0;
        for (CartLine line : cart) {
            Product match = null;
            for (Product product : catalogue) {          // runs up to m times per line
                if (product.sku().equals(line.sku())) {
                    match = product;
                    break;
                }
            }
            if (match == null) {
                throw new NoSuchElementException("Unknown SKU " + line.sku());
            }
            total = Math.addExact(total, Math.multiplyExact(match.pricePaise(), line.quantity()));
        }
        return total;
    }
    // endregion nested

    // region indexed
    /** O(m + c) on average: index the catalogue once, then one map lookup per cart line. */
    public static long totalIndexed(List<CartLine> cart, List<Product> catalogue) {
        Map<String, Long> priceBySku = HashMap.newHashMap(catalogue.size());
        for (Product product : catalogue) {              // m steps, once
            priceBySku.put(product.sku(), product.pricePaise());
        }
        long total = 0;
        for (CartLine line : cart) {                     // c steps
            Long price = priceBySku.get(line.sku());     // O(1) on average
            if (price == null) {
                throw new NoSuchElementException("Unknown SKU " + line.sku());
            }
            total = Math.addExact(total, Math.multiplyExact(price, line.quantity()));
        }
        return total;
    }
    // endregion indexed

    // region count
    /**
     * How many SKU comparisons the nested loop makes: for each line, the position of its
     * product in the catalogue (1-based). The worst case, every product at the end, is c * m.
     */
    public static long nestedComparisons(List<CartLine> cart, List<Product> catalogue) {
        long comparisons = 0;
        for (CartLine line : cart) {
            int position = 0;
            for (Product product : catalogue) {
                position++;
                if (product.sku().equals(line.sku())) {
                    break;
                }
            }
            comparisons += position;
        }
        return comparisons;
    }
    // endregion count
}
