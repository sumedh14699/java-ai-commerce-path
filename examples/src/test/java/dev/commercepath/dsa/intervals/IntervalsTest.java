package dev.commercepath.dsa.intervals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.intervals.Intervals.Interval;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class IntervalsTest {

    private static List<Interval> list(int... startEnd) {
        List<Interval> out = new ArrayList<>();
        for (int i = 0; i < startEnd.length; i += 2) {
            out.add(new Interval(startEnd[i], startEnd[i + 1]));
        }
        return out;
    }

    @Test
    void mergesOverlappingAndTouchingIntervals() {
        assertThat(Intervals.merge(list(2, 5, 4, 9, 11, 13, 13, 16, 20, 22))).isEqualTo(list(2, 9, 11, 16, 20, 22));
        assertThat(Intervals.merge(list(1, 10, 2, 3, 4, 5, 4, 5))).isEqualTo(list(1, 10));     // nested and repeated
        assertThat(Intervals.merge(list(5, 6, 1, 2))).isEqualTo(list(1, 2, 5, 6));             // unsorted input
        assertThat(Intervals.merge(list())).isEmpty();
        assertThat(Intervals.merge(list(4, 5))).isEqualTo(list(4, 5));
        assertThatIllegalArgumentException().isThrownBy(() -> new Interval(3, 3));
        assertThatIllegalArgumentException().isThrownBy(() -> new Interval(4, 3));
    }

    @Test
    void touchingIsNotOverlapping() {
        assertThat(new Interval(1, 3).overlaps(new Interval(3, 5))).isFalse();
        assertThat(new Interval(1, 3).joinsWith(new Interval(3, 5))).isTrue();
        assertThat(new Interval(1, 4).overlaps(new Interval(3, 5))).isTrue();
        assertThat(new Interval(1, 2).joinsWith(new Interval(3, 5))).isFalse();
        assertThat(new Interval(1, 9).overlaps(new Interval(3, 5))).isTrue();                   // nested
    }

    @Test
    void insertsIntoASortedList() {
        assertThat(Intervals.insert(list(0, 2, 4, 6, 7, 8, 9, 11, 14, 18), new Interval(5, 9)))
                .isEqualTo(list(0, 2, 4, 11, 14, 18));                                              // touches 9-11 too
        assertThat(Intervals.insert(list(), new Interval(5, 9))).isEqualTo(list(5, 9));
        assertThat(Intervals.insert(list(1, 2), new Interval(5, 9))).isEqualTo(list(1, 2, 5, 9));
        assertThat(Intervals.insert(list(10, 12), new Interval(5, 9))).isEqualTo(list(5, 9, 10, 12));
        assertThat(Intervals.insert(list(1, 20), new Interval(5, 9))).isEqualTo(list(1, 20));
        assertThat(Intervals.insert(list(1, 5), new Interval(5, 9))).isEqualTo(list(1, 9));     // touches at its start
        assertThatIllegalArgumentException().isThrownBy(() -> Intervals.insert(list(5, 6, 1, 2), new Interval(3, 4)));
        assertThatIllegalArgumentException().isThrownBy(() -> Intervals.insert(list(1, 3, 3, 4), new Interval(8, 9)));
    }

    @Test
    void countsTheMostRunningAtOnce() {
        assertThat(Intervals.mostAtOnce(list(9, 11, 10, 12, 11, 13, 9, 15))).isEqualTo(3);
        assertThat(Intervals.mostAtOnce(list(1, 2, 2, 3, 3, 4))).isOne();                     // back to back
        assertThat(Intervals.mostAtOnce(list(1, 5, 1, 5, 1, 5))).isEqualTo(3);
        assertThat(Intervals.mostAtOnce(list())).isZero();
        assertThat(Intervals.mostAtOnce(list(7, 8))).isOne();
    }

    @Test
    void agreesWithSlowerMethodsOnRandomInput() {
        Random random = new Random(191);
        for (int round = 0; round < 400; round++) {
            List<Interval> intervals = new ArrayList<>();
            for (int i = random.nextInt(10); i > 0; i--) {
                int start = random.nextInt(30);
                intervals.add(new Interval(start, start + 1 + random.nextInt(6)));
            }
            List<Interval> merged = Intervals.merge(intervals);
            assertThat(merged).isEqualTo(Intervals.mergeByRepeating(intervals));
            for (int i = 1; i < merged.size(); i++) {
                assertThat(merged.get(i).start()).isGreaterThan(merged.get(i - 1).end());   // a real gap between
            }
            int start = random.nextInt(30);
            Interval added = new Interval(start, start + 1 + random.nextInt(8));
            List<Interval> withAdded = new ArrayList<>(merged);
            withAdded.add(added);
            assertThat(Intervals.insert(merged, added)).isEqualTo(Intervals.merge(withAdded));
            assertThat(Intervals.mostAtOnce(intervals)).isEqualTo(mostAtOnceByCounting(intervals));
        }
    }

    /** Counts the intervals running at each start time: O(n²). */
    private static int mostAtOnceByCounting(List<Interval> intervals) {
        return intervals.stream()
                .mapToInt(at -> (int) intervals.stream().filter(x -> x.start() <= at.start() && at.start() < x.end()).count())
                .max()
                .orElse(0);
    }

    @Test
    void handlesAHundredThousandIntervalsAndExtremeValues() {
        List<Interval> many = new ArrayList<>();
        for (int i = 100_000; i > 0; i--) {
            many.add(new Interval(2 * i, 2 * i + 1));                       // separate, given in reverse
        }
        assertThat(Intervals.merge(many)).hasSize(100_000);
        many.add(new Interval(0, 300_000));
        assertThat(Intervals.merge(many)).isEqualTo(list(0, 300_000));
        assertThat(Intervals.mostAtOnce(many)).isEqualTo(2);
        // Sorting by subtraction would overflow here; the comparator does not.
        assertThat(Intervals.merge(list(Integer.MAX_VALUE - 1, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE + 1)))
                .isEqualTo(list(Integer.MIN_VALUE, Integer.MIN_VALUE + 1, Integer.MAX_VALUE - 1, Integer.MAX_VALUE));
    }
}
