package dev.commercepath.dsa.intervals;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Promotions run on calendar days, and the last day counts: a sale from 1 to 3 November runs on
 * three days. The code turns each one into a half-open range that ends on the day after the last
 * day. Then a sale that ends on 3 November and one that starts on 4 November touch, and do not
 * overlap.
 */
public final class PromotionCalendar {

    private PromotionCalendar() {
    }

    // region model
    public record Promotion(String code, String sku, LocalDate firstDay, LocalDate lastDay) {
        public Promotion {
            Objects.requireNonNull(code);
            Objects.requireNonNull(sku);
            if (lastDay.isBefore(firstDay)) {
                throw new IllegalArgumentException(code + " ends before it starts");
            }
        }

        /** The day after the last day: the end of the half-open range. */
        LocalDate endExclusive() {
            return lastDay.plusDays(1);
        }
    }

    /** Two promotions on the same product that share the days from first to last, inclusive. */
    public record Clash(String sku, String earlier, String later, LocalDate first, LocalDate last) {
    }

    /** Days from first to last, inclusive. */
    public record DayRange(LocalDate first, LocalDate last) {
    }
    // endregion model

    private static final Comparator<Promotion> BY_START =
            Comparator.comparing(Promotion::firstDay).thenComparing(Promotion::code);

    // region clashes
    /**
     * For each promotion that shares a day with an earlier one on the same product, the clash with
     * the earlier promotion that runs latest. One clash per promotion is enough to reject a plan;
     * listing every pair could take O(n²). O(n log n).
     */
    public static List<Clash> clashes(List<Promotion> promotions) {
        List<Clash> found = new ArrayList<>();
        for (List<Promotion> forSku : bySku(promotions).values()) {
            Promotion longest = null;                   // of those seen so far, the one that ends last
            for (Promotion p : forSku) {
                if (longest != null && p.firstDay().isBefore(longest.endExclusive())) {
                    LocalDate last = p.lastDay().isBefore(longest.lastDay()) ? p.lastDay() : longest.lastDay();
                    found.add(new Clash(p.sku(), longest.code(), p.code(), p.firstDay(), last));
                }
                if (longest == null || p.lastDay().isAfter(longest.lastDay())) {
                    longest = p;
                }
            }
        }
        return found;
    }
    // endregion clashes

    // region days-on-promotion
    /** The days some promotion runs on this product, joined into separate ranges. O(n log n). */
    public static List<DayRange> daysOnPromotion(List<Promotion> promotions, String sku) {
        List<DayRange> ranges = new ArrayList<>();
        LocalDate first = null;                         // the range being built starts here
        Promotion reach = null;                         // and runs as long as this promotion does
        for (Promotion p : bySku(promotions).getOrDefault(sku, List.of())) {
            if (reach != null && !p.firstDay().isAfter(reach.endExclusive())) {    // overlaps, or starts the next day
                if (p.lastDay().isAfter(reach.lastDay())) {
                    reach = p;
                }
            } else {
                if (reach != null) {
                    ranges.add(new DayRange(first, reach.lastDay()));
                }
                first = p.firstDay();
                reach = p;
            }
        }
        if (reach != null) {
            ranges.add(new DayRange(first, reach.lastDay()));
        }
        return ranges;
    }
    // endregion days-on-promotion

    private static Map<String, List<Promotion>> bySku(List<Promotion> promotions) {
        Map<String, List<Promotion>> bySku = new TreeMap<>();
        for (Promotion p : promotions) {
            bySku.computeIfAbsent(p.sku(), k -> new ArrayList<>()).add(p);
        }
        bySku.values().forEach(list -> list.sort(BY_START));
        return bySku;
    }
}
