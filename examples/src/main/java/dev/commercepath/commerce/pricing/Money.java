package dev.commercepath.commerce.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** Money is a whole number of paise in a {@code long}. Adding whole numbers never drifts. */
public final class Money {

    private Money() {}

    // region percent
    /**
     * {@code percent}% of an amount, to the nearest paisa. An exact half paisa
     * rounds away from zero.
     */
    public static long percentOf(long paise, int percent) {
        return BigDecimal.valueOf(paise)
                .multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }
    // endregion percent

    // region split
    /**
     * Splits an amount across lines in proportion to their weights, so that the
     * parts add up to exactly the amount. Each line first gets the whole paise of
     * its share. The paise left over go one each to the lines that lost the largest
     * fractions, and to the earlier line when two lost the same.
     */
    public static long[] split(long amount, List<Long> weights) {
        long total = weights.stream().mapToLong(Long::longValue).sum();
        long[] parts = new long[weights.size()];
        if (amount == 0) {
            return parts;
        }
        if (amount < 0 || total <= 0) {
            throw new IllegalArgumentException("cannot split " + amount + " by weights " + weights);
        }
        long[] lost = new long[weights.size()];
        long given = 0;
        for (int i = 0; i < parts.length; i++) {
            // multiplyExact throws instead of overflowing quietly
            long scaled = Math.multiplyExact(amount, weights.get(i));
            parts[i] = scaled / total;
            lost[i] = scaled % total;
            given += parts[i];
        }
        Integer[] byLargestLoss =
                IntStream.range(0, parts.length).boxed().toArray(Integer[]::new);
        // a stable sort, so equal losses stay in line order
        Arrays.sort(byLargestLoss,
                Comparator.comparingLong((Integer i) -> lost[i]).reversed());
        for (int k = 0; k < amount - given; k++) {
            parts[byLargestLoss[k]]++;
        }
        return parts;
    }
    // endregion split

    // region rupees
    /**
     * "₹1,23,456.50": Indian grouping puts commas after the thousands, then after every
     * two digits.
     */
    public static String rupees(long paise) {
        long abs = Math.abs(paise);
        String digits = Long.toString(abs / 100);
        // the last three digits, then pairs of digits working left
        int end = digits.length();
        int start = Math.max(0, end - 3);
        StringBuilder grouped = new StringBuilder(digits.substring(start, end));
        while (start > 0) {
            end = start;
            start = Math.max(0, end - 2);
            grouped.insert(0, digits.substring(start, end) + ",");
        }
        return (paise < 0 ? "-" : "") + "₹" + grouped + String.format(Locale.ROOT, ".%02d", abs % 100);
    }
    // endregion rupees
}
