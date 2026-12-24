package dev.commercepath.dsa.intervals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ranges on a line: times, dates, prices, IP addresses. Every interval here includes its start and
 * ends just before its end, so [1, 3) and [3, 5) touch without overlapping. Merging joins them
 * anyway, because together they cover [1, 5) with no gap.
 */
public final class Intervals {

    private Intervals() {
    }

    // region model
    public record Interval(int start, int end) {
        public Interval {
            if (end <= start) {
                throw new IllegalArgumentException("An interval must end after it starts: " + start + "-" + end);
            }
        }

        /** True if the two share a moment. Touching ends do not count. */
        public boolean overlaps(Interval other) {
            return start < other.end && other.start < end;
        }

        /** True if joining the two leaves no gap: they overlap or touch. */
        public boolean joinsWith(Interval other) {
            return start <= other.end && other.start <= end;
        }
    }
    // endregion model

    private static final Comparator<Interval> BY_START = Comparator.comparingInt(Interval::start);

    // region brute-force
    /** Join any two intervals that overlap or touch, and repeat until no pair does: O(n³). */
    public static List<Interval> mergeByRepeating(List<Interval> intervals) {
        List<Interval> list = new ArrayList<>(intervals);
        boolean joined = true;
        while (joined) {
            joined = false;
            search:
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    Interval a = list.get(i);
                    Interval b = list.get(j);
                    if (a.joinsWith(b)) {
                        list.set(i, new Interval(Math.min(a.start(), b.start()), Math.max(a.end(), b.end())));
                        list.remove(j);
                        joined = true;
                        break search;
                    }
                }
            }
        }
        list.sort(BY_START);
        return list;
    }
    // endregion brute-force

    // region merge
    /** O(n log n): sort by start, then extend the last merged interval or start a new one. */
    public static List<Interval> merge(List<Interval> intervals) {
        List<Interval> byStart = new ArrayList<>(intervals);
        byStart.sort(BY_START);
        List<Interval> merged = new ArrayList<>();
        for (Interval next : byStart) {
            int lastIndex = merged.size() - 1;
            if (lastIndex >= 0 && next.start() <= merged.get(lastIndex).end()) {   // no gap: join
                Interval last = merged.get(lastIndex);
                merged.set(lastIndex, new Interval(last.start(), Math.max(last.end(), next.end())));
            } else {
                merged.add(next);                       // a gap, or the first one: a new range
            }
        }
        return merged;
    }
    // endregion merge

    // region insert
    /** Adds one interval to a sorted list of separate intervals, joining where needed: O(n). */
    public static List<Interval> insert(List<Interval> sorted, Interval added) {
        for (int k = 1; k < sorted.size(); k++) {
            if (sorted.get(k).start() <= sorted.get(k - 1).end()) {
                throw new IllegalArgumentException("The list must be sorted, with a gap between intervals");
            }
        }
        List<Interval> out = new ArrayList<>();
        int i = 0;
        while (i < sorted.size() && sorted.get(i).end() < added.start()) {
            out.add(sorted.get(i++));                   // wholly before it, with a gap
        }
        int start = added.start();
        int end = added.end();
        while (i < sorted.size() && sorted.get(i).start() <= end) {
            start = Math.min(start, sorted.get(i).start());   // overlaps or touches: absorb it
            end = Math.max(end, sorted.get(i).end());
            i++;
        }
        out.add(new Interval(start, end));
        while (i < sorted.size()) {
            out.add(sorted.get(i++));                   // wholly after it
        }
        return out;
    }
    // endregion insert

    // region most-at-once
    /** The most intervals running at the same moment: rooms needed, promotions live at once. O(n log n). */
    public static int mostAtOnce(List<Interval> intervals) {
        int[] starts = intervals.stream().mapToInt(Interval::start).sorted().toArray();
        int[] ends = intervals.stream().mapToInt(Interval::end).sorted().toArray();
        int running = 0;
        int most = 0;
        int e = 0;
        for (int s : starts) {
            while (e < ends.length && ends[e] <= s) {   // ended at or before this start: one fewer running
                running--;
                e++;
            }
            running++;
            most = Math.max(most, running);
        }
        return most;
    }
    // endregion most-at-once
}
