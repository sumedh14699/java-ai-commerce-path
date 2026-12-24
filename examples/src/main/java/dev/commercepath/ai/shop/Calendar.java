package dev.commercepath.ai.shop;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The next week's dates with their weekdays, for a prompt. Giving the model the dates is more reliable than
 * asking it to work out which date "Friday" is.
 */
public final class Calendar {

    /** "Thu 2026-12-24, Fri 2026-12-25, ..." for today and the six days after it. */
    public static String nextSevenDays(LocalDate today) {
        return IntStream.range(0, 7)
                .mapToObj(today::plusDays)
                .map(d -> d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + d)
                .collect(Collectors.joining(", "));
    }

    private Calendar() {
    }
}
