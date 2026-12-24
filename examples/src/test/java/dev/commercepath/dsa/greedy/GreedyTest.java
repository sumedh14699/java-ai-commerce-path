package dev.commercepath.dsa.greedy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.greedy.Greedy.Booking;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GreedyTest {

    private static List<Booking> bookings(int... startEnd) {
        List<Booking> list = new ArrayList<>();
        for (int i = 0; i < startEnd.length; i += 2) {
            list.add(new Booking(startEnd[i], startEnd[i + 1]));
        }
        return list;
    }

    @Test
    void keepsTheBookingThatEndsFirst() {
        assertThat(Greedy.mostBookings(bookings(9, 11, 10, 12, 11, 13, 13, 15, 9, 15)))
                .containsExactly(new Booking(9, 11), new Booking(11, 13), new Booking(13, 15));
        // The rules that look just as sensible fail. Earliest start would keep only 0-10:
        assertThat(Greedy.mostBookings(bookings(0, 10, 1, 2, 3, 4))).hasSize(2);
        // Shortest first would keep only 4-7, which blocks both others:
        assertThat(Greedy.mostBookings(bookings(0, 5, 4, 7, 6, 11))).containsExactly(new Booking(0, 5), new Booking(6, 11));
    }

    @Test
    void handlesNoBookingsOneTouchingAndRepeats() {
        assertThat(Greedy.mostBookings(List.of())).isEmpty();
        assertThat(Greedy.mostBookingsByEverySubset(List.of())).isZero();
        assertThat(Greedy.mostBookings(bookings(3, 4))).containsExactly(new Booking(3, 4));
        assertThat(Greedy.mostBookings(bookings(1, 2, 2, 3))).hasSize(2);           // touching is not overlapping
        assertThat(Greedy.mostBookings(bookings(1, 3, 1, 3, 1, 3))).hasSize(1);
        assertThatIllegalArgumentException().isThrownBy(() -> new Booking(3, 3));
        assertThatIllegalArgumentException().isThrownBy(() -> new Booking(5, 4));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Greedy.mostBookingsByEverySubset(bookings(many(Greedy.MAX_BRUTE_FORCE + 1))));
    }

    private static int[] many(int n) {
        int[] startEnd = new int[2 * n];
        for (int i = 0; i < n; i++) {
            startEnd[2 * i] = i;
            startEnd[2 * i + 1] = i + 1;
        }
        return startEnd;
    }

    @Test
    void agreesWithTryingEverySubset() {
        Random random = new Random(181);
        for (int round = 0; round < 400; round++) {
            List<Booking> list = new ArrayList<>();
            for (int i = random.nextInt(13); i > 0; i--) {
                int start = random.nextInt(20);
                list.add(new Booking(start, start + 1 + random.nextInt(8)));
            }
            List<Booking> kept = Greedy.mostBookings(list);
            assertThat(kept).hasSize(Greedy.mostBookingsByEverySubset(list));
            assertThat(list).containsAll(kept);
            for (int i = 1; i < kept.size(); i++) {
                assertThat(kept.get(i).start()).isGreaterThanOrEqualTo(kept.get(i - 1).end());
            }
        }
    }

    @Test
    void schedulesAHundredThousandBookings() {
        List<Booking> list = new ArrayList<>();
        for (int i = 100_000; i > 0; i--) {
            list.add(new Booking(i - 1, i));                    // back to back, given in reverse
            list.add(new Booking(0, i + 1));                    // and one long booking per slot
        }
        assertThat(Greedy.mostBookings(list)).hasSize(100_000);
    }

    @Test
    void reachesTheLastSquareOrGetsStuck() {
        assertThat(Greedy.canReachEnd(new int[] {2, 0, 3, 1, 0, 2})).isTrue();
        assertThat(Greedy.canReachEnd(new int[] {1, 2, 0, 0, 3})).isFalse();       // the 0s on squares 2 and 3 stop every path
        assertThat(Greedy.canReachEnd(new int[] {0})).isTrue();                     // already there
        assertThat(Greedy.canReachEnd(new int[] {0, 1})).isFalse();
        assertThat(Greedy.canReachEnd(new int[] {Integer.MAX_VALUE, 0, 0})).isTrue();   // no overflow
        assertThatIllegalArgumentException().isThrownBy(() -> Greedy.canReachEnd(new int[] {}));
        assertThatIllegalArgumentException().isThrownBy(() -> Greedy.canReachEnd(new int[] {1, -1, 1}));

        int[] ones = new int[100_000];
        Arrays.fill(ones, 1);
        assertThat(Greedy.canReachEnd(ones)).isTrue();
        ones[50_000] = 0;
        assertThat(Greedy.canReachEnd(ones)).isFalse();

        Random random = new Random(182);
        for (int round = 0; round < 400; round++) {
            int[] steps = random.ints(1 + random.nextInt(12), 0, 4).toArray();
            assertThat(Greedy.canReachEnd(steps)).isEqualTo(reachableByMarking(steps));
        }
    }

    /** Marks every square each reachable square can jump to: O(n · max step). */
    private static boolean reachableByMarking(int[] steps) {
        boolean[] reached = new boolean[steps.length];
        reached[0] = true;
        for (int i = 0; i < steps.length; i++) {
            for (int j = i + 1; reached[i] && j <= i + steps[i] && j < steps.length; j++) {
                reached[j] = true;
            }
        }
        return reached[steps.length - 1];
    }

    @Test
    void findsTheStationToStartFrom() {
        assertThat(Greedy.startingStation(new int[] {4, 1, 6, 2}, new int[] {3, 3, 2, 4})).isEqualTo(2);
        assertThat(Greedy.startingStation(new int[] {2, 2, 2}, new int[] {3, 2, 2})).isEqualTo(-1);      // one short in total
        assertThat(Greedy.startingStation(new int[] {}, new int[] {})).isEqualTo(-1);
        assertThat(Greedy.startingStation(new int[] {5}, new int[] {5})).isZero();
        assertThat(Greedy.startingStation(new int[] {4}, new int[] {5})).isEqualTo(-1);
        assertThat(Greedy.startingStation(new int[] {3, 3}, new int[] {3, 3})).isZero();
        int[] bigFuel = new int[100_000];
        int[] bigCost = new int[100_000];
        Arrays.fill(bigFuel, Integer.MAX_VALUE);                // the total passes what an int holds
        bigFuel[0] = 0;
        bigCost[0] = Integer.MAX_VALUE;
        assertThat(Greedy.startingStation(bigFuel, bigCost)).isOne();
        assertThatIllegalArgumentException().isThrownBy(() -> Greedy.startingStation(new int[] {1}, new int[] {}));

        Random random = new Random(183);
        for (int round = 0; round < 400; round++) {
            int n = random.nextInt(9);
            int[] fuel = random.ints(n, 0, 6).toArray();
            int[] cost = random.ints(n, 0, 6).toArray();
            assertThat(Greedy.startingStation(fuel, cost)).isEqualTo(firstStartThatWorks(fuel, cost));
        }
    }

    /** Drives round from each station in turn: O(n²). */
    private static int firstStartThatWorks(int[] fuel, int[] cost) {
        for (int start = 0; start < fuel.length; start++) {
            long tank = 0;
            boolean ok = true;
            for (int k = 0; k < fuel.length && ok; k++) {
                int i = (start + k) % fuel.length;
                tank += fuel[i] - cost[i];
                ok = tank >= 0;
            }
            if (ok) {
                return start;
            }
        }
        return -1;
    }

    @Test
    void givesTheFewestCoupons() {
        assertThat(Greedy.fewestCoupons(new int[] {5, 2, 8, 8, 1})).isEqualTo(8);     // 2 1 2 2 1
        assertThat(Greedy.fewestCoupons(new int[] {4, 6, 6})).isEqualTo(4);          // 1 2 1: equal ratings need not match
        assertThat(Greedy.fewestCoupons(new int[] {})).isZero();
        assertThat(Greedy.fewestCoupons(new int[] {7})).isOne();
        assertThat(Greedy.fewestCoupons(new int[] {4, 4, 4})).isEqualTo(3);

        int[] rising = new int[100_000];
        Arrays.setAll(rising, i -> i);
        assertThat(Greedy.fewestCoupons(rising)).isEqualTo(5_000_050_000L);           // more than an int holds

        Random random = new Random(184);
        for (int round = 0; round < 400; round++) {
            int[] ratings = random.ints(random.nextInt(10), 0, 5).toArray();
            assertThat(Greedy.fewestCoupons(ratings)).isEqualTo(couponsByRaising(ratings));
        }
    }

    /** Starts everyone at one and raises anyone who breaks the rule, until nobody does. */
    private static long couponsByRaising(int[] ratings) {
        int[] give = new int[ratings.length];
        Arrays.fill(give, 1);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < ratings.length; i++) {
                for (int j : new int[] {i - 1, i + 1}) {
                    if (j >= 0 && j < ratings.length && ratings[i] > ratings[j] && give[i] <= give[j]) {
                        give[i] = give[j] + 1;
                        changed = true;
                    }
                }
            }
        }
        return Arrays.stream(give).asLongStream().sum();
    }
}
