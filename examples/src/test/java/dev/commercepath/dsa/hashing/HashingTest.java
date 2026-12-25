package dev.commercepath.dsa.hashing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.hashing.Hashing.Pair;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/hashing.test.ts. */
class HashingTest {

    @Nested
    class TwoSum {

        @Test
        void findsThePair() {
            assertThat(Hashing.twoSum(new int[] {4, 12, 9, 6, 13}, 15)).contains(new Pair(2, 3));
            assertThat(Hashing.twoSum(new int[] {5, 2, 8}, 10)).contains(new Pair(1, 2));   // 5 must not pair with itself
        }

        @Test
        void handlesEmptyAndSingleInput() {
            assertThat(Hashing.twoSum(new int[] {}, 1)).isEmpty();
            assertThat(Hashing.twoSum(new int[] {5}, 10)).isEmpty();  // one value cannot pair with itself
        }

        @Test
        void handlesDuplicates() {
            assertThat(Hashing.twoSum(new int[] {5, 5}, 10)).contains(new Pair(0, 1));
            assertThat(Hashing.twoSum(new int[] {1, 1, 1}, 3)).isEmpty();
        }

        @Test
        void handlesNegativesAndNoAnswer() {
            assertThat(Hashing.twoSum(new int[] {-3, 4, 3, 90}, 0)).contains(new Pair(0, 2));
            assertThat(Hashing.twoSum(new int[] {1, 2, 3}, 100)).isEmpty();
        }

        @Test
        void doesNotOverflow() {
            int[] values = {Integer.MAX_VALUE, Integer.MIN_VALUE, 1};
            assertThat(Hashing.twoSum(values, -1)).contains(new Pair(0, 1));
            assertThat(Hashing.twoSumBruteForce(values, -1)).contains(new Pair(0, 1));
        }

        @Test
        void agreesWithBruteForceOnRandomInput() {
            Random random = new Random(5);
            for (int trial = 0; trial < 2_000; trial++) {
                int[] values = random.ints(random.nextInt(12), -20, 21).toArray();
                int target = random.nextInt(41) - 20;
                Optional<Pair> fast = Hashing.twoSum(values, target);
                Optional<Pair> slow = Hashing.twoSumBruteForce(values, target);
                assertThat(fast.isPresent()).isEqualTo(slow.isPresent());
                fast.ifPresent(p -> assertThat((long) values[p.first()] + values[p.second()]).isEqualTo(target));
            }
        }

        @Test
        void handlesALargeInput() {
            int[] values = new int[200_000];
            for (int i = 0; i < values.length; i++) {
                values[i] = i * 2;  // all even
            }
            assertThat(Hashing.twoSum(values, 3)).isEmpty();
            // The first i whose partner came earlier: 99,999, partner 99,998 (2 * 99,998 + 2 * 99,999 = 399,994).
            assertThat(Hashing.twoSum(values, 399_994)).contains(new Pair(99_998, 99_999));
        }
    }

    @Nested
    class Duplicates {

        @Test
        void findsTheFirstRepeat() {
            assertThat(Hashing.firstRepeat(List.of("ord-1", "ord-2", "ord-1", "ord-2"))).contains("ord-1");
        }

        @Test
        void handlesNoRepeatsEmptyAndOne() {
            assertThat(Hashing.firstRepeat(List.of("a", "b", "c"))).isEmpty();
            assertThat(Hashing.firstRepeat(List.of())).isEmpty();
            assertThat(Hashing.firstRepeat(List.of("a"))).isEmpty();
        }
    }

    @Nested
    class PrefixCount {

        @Test
        void countsRuns() {
            assertThat(Hashing.countRunsWithSum(new int[] {1, 1, 1}, 2)).isEqualTo(2);
            assertThat(Hashing.countRunsWithSum(new int[] {1, 2, 3}, 3)).isEqualTo(2);
        }

        @Test
        void worksWithNegativeValuesAndZeros() {
            assertThat(Hashing.countRunsWithSum(new int[] {1, -1, 0}, 0)).isEqualTo(3);
            assertThat(Hashing.countRunsWithSum(new int[] {0, 0, 0}, 0)).isEqualTo(6);
        }

        @Test
        void handlesEmptyAndOne() {
            assertThat(Hashing.countRunsWithSum(new int[] {}, 0)).isZero();
            assertThat(Hashing.countRunsWithSum(new int[] {5}, 5)).isEqualTo(1);
        }

        @Test
        void agreesWithBruteForce() {
            Random random = new Random(11);
            for (int trial = 0; trial < 500; trial++) {
                int[] values = random.ints(random.nextInt(15), -5, 6).toArray();
                int target = random.nextInt(11) - 5;
                long brute = 0;
                for (int i = 0; i < values.length; i++) {
                    long sum = 0;
                    for (int j = i; j < values.length; j++) {
                        sum += values[j];
                        if (sum == target) {
                            brute++;
                        }
                    }
                }
                assertThat(Hashing.countRunsWithSum(values, target)).isEqualTo(brute);
            }
        }
    }

    /** The second worked problem. It has no visualizer. */
    @Nested
    class DivisiblePairs {

        private long bruteForce(int[] values, int k) {
            long pairs = 0;
            for (int i = 0; i < values.length; i++) {
                for (int j = i + 1; j < values.length; j++) {
                    if (((long) values[i] + values[j]) % k == 0) {
                        pairs++;
                    }
                }
            }
            return pairs;
        }

        @Test
        void countsPairsIncludingNegativeValues() {
            // 7+13, 7+8, 2+13, 2+8, -3+13 and -3+8. With % instead of floorMod, -3 finds no partner.
            assertThat(Hashing.pairsDivisibleBy(new int[] {7, 2, 13, 8, -3}, 5)).isEqualTo(6);
        }

        @Test
        void handlesEmptyAndOne() {
            assertThat(Hashing.pairsDivisibleBy(new int[] {}, 5)).isZero();
            assertThat(Hashing.pairsDivisibleBy(new int[] {10}, 5)).isZero();   // a value cannot pair with itself
        }

        @Test
        void handlesDuplicatesAndTheHalfwayRemainder() {
            assertThat(Hashing.pairsDivisibleBy(new int[] {5, 5, 5, 5}, 5)).isEqualTo(6);
            assertThat(Hashing.pairsDivisibleBy(new int[] {3, 3, 3}, 6)).isEqualTo(3);   // remainder 3 pairs with 3
            assertThat(Hashing.pairsDivisibleBy(new int[] {1, 2, 3, 4}, 1)).isEqualTo(6);   // every pair
        }

        @Test
        void handlesTheExtremeIntValues() {
            assertThat(Hashing.pairsDivisibleBy(new int[] {Integer.MIN_VALUE, Integer.MAX_VALUE}, 1)).isEqualTo(1);
            assertThat(Hashing.pairsDivisibleBy(new int[] {Integer.MAX_VALUE, 0}, Integer.MAX_VALUE)).isEqualTo(1);
            // MIN_VALUE + 1 is -MAX_VALUE, a multiple of MAX_VALUE.
            assertThat(Hashing.pairsDivisibleBy(new int[] {Integer.MIN_VALUE, 1}, Integer.MAX_VALUE)).isEqualTo(1);
        }

        @Test
        void rejectsAKThatIsNotPositive() {
            assertThatThrownBy(() -> Hashing.pairsDivisibleBy(new int[] {1}, 0))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Hashing.pairsDivisibleBy(new int[] {1}, -3))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void agreesWithBruteForceOnRandomInput() {
            Random random = new Random(17);
            for (int trial = 0; trial < 2_000; trial++) {
                int[] values = random.ints(random.nextInt(20), -50, 51).toArray();
                int k = 1 + random.nextInt(12);
                assertThat(Hashing.pairsDivisibleBy(values, k)).isEqualTo(bruteForce(values, k));
            }
        }

        @Test
        void countsMorePairsThanAnIntHolds() {
            int[] values = new int[200_000];
            Arrays.setAll(values, i -> 3 * i);
            long n = values.length;
            assertThat(Hashing.pairsDivisibleBy(values, 3))
                    .isEqualTo(n * (n - 1) / 2)
                    .isEqualTo(19_999_900_000L)
                    .isGreaterThan(Integer.MAX_VALUE);
        }
    }
}
