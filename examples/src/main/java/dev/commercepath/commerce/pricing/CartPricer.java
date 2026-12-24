package dev.commercepath.commerce.pricing;

import static dev.commercepath.commerce.pricing.Money.rupees;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Prices a cart in a fixed order, written down so support staff and tests can follow it:
 *
 * <ol>
 *   <li>Each line costs its unit price times its quantity.
 *   <li>Each line gets the best automatic sale that matches it. Sales do not stack on one another.
 *   <li>At most one coupon applies, to what the lines cost after their sales, and its discount is shared across
 *       the lines it covers.
 * </ol>
 */
public final class CartPricer {

    /** A line as the cart holds it, with the unit price the price list gave for this customer and moment. */
    public record Line(String sku, int quantity, long unitPaise, Set<String> tags) {}

    /** An automatic sale, such as 10% off everything tagged "running shoes". */
    public record Sale(String name, String tag, int percent) {}

    // region coupon
    /** A code the shopper types in. Only one per order. */
    public sealed interface Coupon {

        String code();

        long minimumPaise();

        /** True if lines already on sale get none of this coupon. */
        boolean excludesSaleItems();

        long discountOn(long eligiblePaise);

        record AmountOff(String code, long amountPaise, long minimumPaise, boolean excludesSaleItems)
                implements Coupon {

            public long discountOn(long eligiblePaise) {
                // never more than the items it covers, so no line goes below zero
                return Math.min(amountPaise, eligiblePaise);
            }
        }

        record PercentOff(String code, int percent, long capPaise, long minimumPaise, boolean excludesSaleItems)
                implements Coupon {

            public long discountOn(long eligiblePaise) {
                return Math.min(Money.percentOf(eligiblePaise, percent), capPaise);
            }
        }
    }
    // endregion coupon

    /** One priced line. The parts add up: gross less sale less coupon is net, for every line. */
    public record PricedLine(String sku, int quantity, long grossPaise, long salePaise, long couponPaise) {

        public long netPaise() {
            return grossPaise - salePaise - couponPaise;
        }
    }

    /** The priced cart, and a line of plain text for each discount given or refused. */
    public record PricedCart(List<PricedLine> lines, long totalPaise, List<String> notes) {}

    private CartPricer() {}

    // region price
    public static PricedCart price(List<Line> lines, List<Sale> sales, Optional<Coupon> coupon) {
        List<String> notes = new ArrayList<>();
        long[] gross = new long[lines.size()];
        long[] sale = new long[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            gross[i] = Math.multiplyExact(line.unitPaise(), line.quantity());
            // the best single sale: 10% and 20% on one line is 20% off,
            // not 30% or 28%
            Optional<Sale> best = sales.stream()
                    .filter(candidate -> line.tags().contains(candidate.tag()))
                    .max(Comparator.comparingInt(Sale::percent));
            if (best.isPresent()) {
                // the percentage of the whole line, rounded once
                sale[i] = Money.percentOf(gross[i], best.get().percent());
                notes.add(best.get().name() + ": " + best.get().percent() + "% off " + line.sku() + ", -"
                        + rupees(sale[i]));
            }
        }
        long[] couponShare = new long[lines.size()];
        coupon.ifPresent(code -> applyCoupon(code, gross, sale, couponShare, notes));

        List<PricedLine> priced = new ArrayList<>();
        long total = 0;
        for (int i = 0; i < lines.size(); i++) {
            PricedLine line = new PricedLine(lines.get(i).sku(), lines.get(i).quantity(), gross[i], sale[i],
                    couponShare[i]);
            priced.add(line);
            total += line.netPaise();
        }
        return new PricedCart(List.copyOf(priced), total, List.copyOf(notes));
    }

    private static void applyCoupon(Coupon coupon, long[] gross, long[] sale, long[] couponShare,
            List<String> notes) {
        List<Integer> covered = new ArrayList<>();
        List<Long> weights = new ArrayList<>();
        for (int i = 0; i < gross.length; i++) {
            if (!(coupon.excludesSaleItems() && sale[i] > 0)) {
                covered.add(i);
                weights.add(gross[i] - sale[i]);
            }
        }
        long eligible = weights.stream().mapToLong(Long::longValue).sum();
        if (eligible == 0) {
            notes.add("Coupon " + coupon.code() + " covers nothing in this cart");
            return;
        }
        if (eligible < coupon.minimumPaise()) {
            notes.add("Coupon " + coupon.code() + " needs " + rupees(coupon.minimumPaise())
                    + " of items it covers; this cart has " + rupees(eligible));
            return;
        }
        long discount = coupon.discountOn(eligible);
        // each line carries its share, so refunding a whole line gives back
        // exactly what was paid for it
        long[] shares = Money.split(discount, weights);
        for (int k = 0; k < covered.size(); k++) {
            couponShare[covered.get(k)] = shares[k];
        }
        notes.add("Coupon " + coupon.code() + ": -" + rupees(discount));
    }
    // endregion price
}
