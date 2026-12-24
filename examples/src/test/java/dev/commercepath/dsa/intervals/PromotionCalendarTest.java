package dev.commercepath.dsa.intervals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.intervals.PromotionCalendar.Clash;
import dev.commercepath.dsa.intervals.PromotionCalendar.DayRange;
import dev.commercepath.dsa.intervals.PromotionCalendar.Promotion;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PromotionCalendarTest {

    private static LocalDate nov(int day) {
        return LocalDate.of(2026, 11, day);
    }

    // region usage
    private static final List<Promotion> PLAN = List.of(
            new Promotion("FESTIVE", "SHOE-9", nov(2), nov(8)),
            new Promotion("FLASH", "SHOE-9", nov(8), nov(8)),          // shares 8 November with FESTIVE
            new Promotion("WEEKEND", "SHOE-9", nov(9), nov(10)),       // starts the day after: no clash
            new Promotion("CAPS20", "CAP-1", nov(1), nov(30)));

    @Test
    void findsPromotionsThatShareADay() {
        assertThat(PromotionCalendar.clashes(PLAN))
                .containsExactly(new Clash("SHOE-9", "FESTIVE", "FLASH", nov(8), nov(8)));
    }

    @Test
    void joinsTheDaysAProductIsOnPromotion() {
        assertThat(PromotionCalendar.daysOnPromotion(PLAN, "SHOE-9"))
                .containsExactly(new DayRange(nov(2), nov(10)));                // 8 and 9 November are next to each other
        assertThat(PromotionCalendar.daysOnPromotion(PLAN, "BAG-4")).isEmpty();
    }
    // endregion usage

    @Test
    void handlesSingleDaysNestingRepeatsAndMonthEnds() {
        Promotion oneDay = new Promotion("A", "X", nov(5), nov(5));
        assertThat(PromotionCalendar.clashes(List.of(oneDay))).isEmpty();
        assertThat(PromotionCalendar.clashes(List.of())).isEmpty();
        assertThat(PromotionCalendar.clashes(List.of(oneDay, new Promotion("B", "X", nov(5), nov(5)))))
                .containsExactly(new Clash("X", "A", "B", nov(5), nov(5)));         // identical days
        assertThat(PromotionCalendar.clashes(List.of(new Promotion("OUTER", "X", nov(1), nov(20)), oneDay)))
                .containsExactly(new Clash("X", "OUTER", "A", nov(5), nov(5)));     // nested
        assertThat(PromotionCalendar.clashes(List.of(oneDay, new Promotion("B", "Y", nov(5), nov(5))))).isEmpty();

        // 28 February 2027 and 1 March 2027 are next to each other; 2028 has a 29 February.
        List<Promotion> monthEnd = List.of(
                new Promotion("FEB", "X", LocalDate.of(2027, 2, 20), LocalDate.of(2027, 2, 28)),
                new Promotion("MAR", "X", LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 5)));
        assertThat(PromotionCalendar.clashes(monthEnd)).isEmpty();
        assertThat(PromotionCalendar.daysOnPromotion(monthEnd, "X"))
                .containsExactly(new DayRange(LocalDate.of(2027, 2, 20), LocalDate.of(2027, 3, 5)));
        List<Promotion> leap = List.of(
                new Promotion("FEB", "X", LocalDate.of(2028, 2, 20), LocalDate.of(2028, 2, 28)),
                new Promotion("MAR", "X", LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 5)));
        assertThat(PromotionCalendar.daysOnPromotion(leap, "X")).hasSize(2);       // 29 February is a gap

        assertThatIllegalArgumentException().isThrownBy(() -> new Promotion("BAD", "X", nov(9), nov(8)));
    }

    @Test
    void agreesWithCheckingEveryDay() {
        Random random = new Random(192);
        for (int round = 0; round < 300; round++) {
            List<Promotion> plan = new ArrayList<>();
            for (int i = random.nextInt(8); i > 0; i--) {
                LocalDate first = nov(1 + random.nextInt(20));
                plan.add(new Promotion("P" + i, random.nextBoolean() ? "X" : "Y", first, first.plusDays(random.nextInt(5))));
            }
            for (String sku : List.of("X", "Y")) {
                List<Promotion> mine = plan.stream().filter(p -> p.sku().equals(sku)).toList();
                // A promotion clashes if any other promotion on the product shares a day with it and starts no later.
                long expected = mine.stream().filter(p -> mine.stream().anyMatch(q -> q != p && sharesADay(p, q) && startsFirst(q, p))).count();
                assertThat(PromotionCalendar.clashes(plan).stream().filter(c -> c.sku().equals(sku))).hasSize((int) expected);
                for (int day = 1; day <= 30; day++) {
                    LocalDate d = nov(day);
                    boolean onPromotion = mine.stream().anyMatch(p -> !d.isBefore(p.firstDay()) && !d.isAfter(p.lastDay()));
                    boolean inRanges = PromotionCalendar.daysOnPromotion(plan, sku).stream()
                            .anyMatch(r -> !d.isBefore(r.first()) && !d.isAfter(r.last()));
                    assertThat(inRanges).as("%s on %s", sku, d).isEqualTo(onPromotion);
                }
            }
        }
    }

    private static boolean sharesADay(Promotion a, Promotion b) {
        return !a.firstDay().isAfter(b.lastDay()) && !b.firstDay().isAfter(a.lastDay());
    }

    /** The order the calendar sorts in: first day, then code. */
    private static boolean startsFirst(Promotion a, Promotion b) {
        int byDay = a.firstDay().compareTo(b.firstDay());
        return byDay < 0 || byDay == 0 && a.code().compareTo(b.code()) < 0;
    }

    @Test
    void checksAHundredThousandPromotions() {
        List<Promotion> plan = new ArrayList<>();
        LocalDate day = LocalDate.of(2026, 1, 1);
        for (int i = 0; i < 100_000; i++) {
            plan.add(new Promotion("P" + i, "X", day.plusDays(i), day.plusDays(i)));   // one a day, back to back
        }
        assertThat(PromotionCalendar.clashes(plan)).isEmpty();
        assertThat(PromotionCalendar.daysOnPromotion(plan, "X")).hasSize(1);
    }
}
