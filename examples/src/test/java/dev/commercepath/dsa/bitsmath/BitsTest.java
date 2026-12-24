package dev.commercepath.dsa.bitsmath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BitsTest {

    // region shifts
    @Test
    void javaShiftsWorkLikeThis() {
        assertThat(-8 >> 1).isEqualTo(-4);                      // >> copies the sign bit in: floor(-8 / 2)
        assertThat(-8 >>> 28).isEqualTo(15);                    // >>> shifts in zeros: the top four bits, 1111
        assertThat(1 << 31).isEqualTo(Integer.MIN_VALUE);       // into the sign bit
        assertThat(1 << 32).isEqualTo(1);                       // only the low five bits of 32 count: 0
        assertThat(1L << 32).isEqualTo(4_294_967_296L);         // a long uses six bits, so up to 63
        assertThat(Integer.toBinaryString(-5)).isEqualTo("11111111111111111111111111111011");
        assertThat(~5).isEqualTo(-6);                           // flipping every bit is -x - 1
    }
    // endregion shifts

    @Test
    void setsClearsAndTestsSingleBits() {
        int mask = Bits.set(Bits.set(0, 0), 3);                 // 1001
        assertThat(mask).isEqualTo(9);
        assertThat(Bits.has(mask, 3)).isTrue();
        assertThat(Bits.has(mask, 2)).isFalse();
        assertThat(Bits.clear(mask, 3)).isOne();
        assertThat(Bits.toggle(mask, 1)).isEqualTo(11);
        assertThat(Bits.has(Bits.set(0, 31), 31)).isTrue();
        assertThat(Bits.set(0, 31)).isNegative();
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.has(1, 32));     // would silently test bit 0
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.set(0, -1));

        assertThat(Bits.lowestBit(12)).isEqualTo(4);            // 1100 -> 0100
        assertThat(Bits.lowestBit(0)).isZero();
        assertThat(Bits.lowestBit(Integer.MIN_VALUE)).isEqualTo(Integer.MIN_VALUE);
        assertThat(Bits.isPowerOfTwo(64)).isTrue();
        assertThat(Bits.isPowerOfTwo(96)).isFalse();
        assertThat(Bits.isPowerOfTwo(1)).isTrue();
        assertThat(Bits.isPowerOfTwo(0)).isFalse();
        assertThat(Bits.isPowerOfTwo(Integer.MIN_VALUE)).isFalse();             // one bit set, but negative
    }

    @Test
    void countsSetBitsIncludingNegatives() {
        for (int x : new int[] {0, 1, 13, 128, 255, -1, -5, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertThat(Bits.countSetBits(x)).as("%d", x).isEqualTo(Bits.countByEveryPosition(x)).isEqualTo(Integer.bitCount(x));
        }
        assertThat(Bits.countSetBits(-1)).isEqualTo(32);
        Random random = new Random(201);
        for (int round = 0; round < 10_000; round++) {
            int x = random.nextInt();
            assertThat(Bits.countSetBits(x)).isEqualTo(Integer.bitCount(x));
            assertThat(Bits.lowestBit(x)).isEqualTo(Integer.lowestOneBit(x));
        }
    }

    @Test
    void findsTheValueWithoutAPair() {
        assertThat(Bits.single(new int[] {6, 3, 9, 3, 9})).isEqualTo(6);
        assertThat(Bits.single(new int[] {7})).isEqualTo(7);
        assertThat(Bits.single(new int[] {-3, 9, -3})).isEqualTo(9);
        assertThat(Bits.single(new int[] {Integer.MIN_VALUE, 0, 0})).isEqualTo(Integer.MIN_VALUE);
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.single(new int[] {}));
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.single(new int[] {1, 1}));
        int[] big = new int[100_001];
        for (int i = 0; i < 50_000; i++) {
            big[2 * i] = i;
            big[2 * i + 1] = i;
        }
        big[100_000] = 123_456;
        assertThat(Bits.single(big)).isEqualTo(123_456);
    }

    @Test
    void addsWithoutPlusAndWrapsLikePlus() {
        assertThat(Bits.add(19, 23)).isEqualTo(42);
        assertThat(Bits.add(-7, 3)).isEqualTo(-4);
        assertThat(Bits.add(Integer.MAX_VALUE, 1)).isEqualTo(Integer.MIN_VALUE);
        assertThat(Bits.add(Integer.MIN_VALUE, Integer.MIN_VALUE)).isZero();
        Random random = new Random(202);
        for (int round = 0; round < 10_000; round++) {
            int a = random.nextInt();
            int b = random.nextInt();
            assertThat(Bits.add(a, b)).isEqualTo(a + b);
        }
    }

    @Test
    void andsARangeByItsCommonPrefix() {
        assertThat(Bits.andOfRange(9, 11)).isEqualTo(8);        // 1001 & 1010 & 1011 = 1000
        assertThat(Bits.andOfRange(0, 0)).isZero();
        assertThat(Bits.andOfRange(9, 9)).isEqualTo(9);
        assertThat(Bits.andOfRange(1, Integer.MAX_VALUE)).isZero();
        assertThat(Bits.andOfRange(Integer.MAX_VALUE, Integer.MAX_VALUE)).isEqualTo(Integer.MAX_VALUE);
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.andOfRange(-1, 3));
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.andOfRange(4, 3));
        Random random = new Random(203);
        for (int round = 0; round < 2_000; round++) {
            int lo = random.nextInt(1 << 12);
            int hi = lo + random.nextInt(300);
            int expected = lo;
            for (int x = lo + 1; x <= hi; x++) {
                expected &= x;
            }
            assertThat(Bits.andOfRange(lo, hi)).isEqualTo(expected);
        }
    }

    @Test
    void listsEverySubsetOnce() {
        List<List<String>> all = Bits.subsets(List.of("cap", "bag", "tee"));
        assertThat(all).hasSize(8).contains(List.of(), List.of("cap", "tee"), List.of("cap", "bag", "tee"));
        assertThat(new HashSet<>(all)).hasSize(8);
        assertThat(Bits.subsets(List.of())).containsExactly(List.of());
        assertThat(Bits.subsets(List.of(1, 1))).containsExactly(List.of(), List.of(1), List.of(1), List.of(1, 1));
        assertThat(Bits.subsets(java.util.Collections.nCopies(Bits.MAX_SUBSET_ITEMS, 0))).hasSize(1 << 20);
        assertThatIllegalArgumentException().isThrownBy(() -> Bits.subsets(java.util.Collections.nCopies(21, 0)));
    }
}
