package dev.commercepath.dsa.bitsmath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.util.OptionalInt;
import java.util.Random;
import org.junit.jupiter.api.Test;

class NumberMathTest {

    @Test
    void findsTheGreatestCommonDivisor() {
        assertThat(NumberMath.gcd(48, 18)).isEqualTo(6);
        assertThat(NumberMath.gcd(18, 48)).isEqualTo(6);
        assertThat(NumberMath.gcd(-48, 18)).isEqualTo(6);
        assertThat(NumberMath.gcd(7, 0)).isEqualTo(7);
        assertThat(NumberMath.gcd(0, 0)).isZero();
        assertThat(NumberMath.gcd(17, 5)).isOne();
        assertThatThrownBy(() -> NumberMath.gcd(Long.MIN_VALUE, 6)).isInstanceOf(ArithmeticException.class);
        assertThat(NumberMath.lcm(4, 6)).isEqualTo(12);
        assertThat(NumberMath.lcm(0, 6)).isZero();
        assertThat(NumberMath.lcm(1L << 40, 1L << 40)).isEqualTo(1L << 40);            // divide first: no overflow
        assertThatThrownBy(() -> NumberMath.lcm(Long.MAX_VALUE, Long.MAX_VALUE - 1)).isInstanceOf(ArithmeticException.class);

        Random random = new Random(204);
        for (int round = 0; round < 2_000; round++) {
            long a = random.nextLong() >> random.nextInt(64);
            long b = random.nextLong() >> random.nextInt(64);
            if (a == Long.MIN_VALUE || b == Long.MIN_VALUE) {
                continue;
            }
            assertThat(NumberMath.gcd(a, b)).isEqualTo(BigInteger.valueOf(a).gcd(BigInteger.valueOf(b)).longValueExact());
        }
    }

    @Test
    void reversesDigitsOrReportsOverflow() {
        assertThat(NumberMath.reverseDigits(456)).hasValue(654);
        assertThat(NumberMath.reverseDigits(-456)).hasValue(-654);
        assertThat(NumberMath.reverseDigits(450)).hasValue(54);
        assertThat(NumberMath.reverseDigits(0)).hasValue(0);
        assertThat(NumberMath.reverseDigits(7)).hasValue(7);
        assertThat(NumberMath.reverseDigits(1_463_847_412)).hasValue(2_147_483_641);       // just fits
        assertThat(NumberMath.reverseDigits(1_999_999_999)).isEmpty();                     // 9,999,999,991
        assertThat(NumberMath.reverseDigits(Integer.MAX_VALUE)).isEmpty();
        assertThat(NumberMath.reverseDigits(Integer.MIN_VALUE)).isEmpty();
        Random random = new Random(205);
        for (int round = 0; round < 10_000; round++) {
            int x = random.nextInt() >> random.nextInt(32);
            assertThat(NumberMath.reverseDigits(x)).isEqualTo(reverseWithALong(x));
        }
    }

    private static OptionalInt reverseWithALong(int x) {
        String digits = new StringBuilder(Long.toString(Math.abs((long) x))).reverse().toString();
        long r = Long.parseLong(digits) * Long.signum(x);
        return r == (int) r ? OptionalInt.of((int) r) : OptionalInt.empty();
    }

    @Test
    void raisesToAPowerBySquaring() {
        assertThat(NumberMath.powMod(2, 10, 1_000)).isEqualTo(24);                         // 1024
        assertThat(NumberMath.powMod(3, 0, 7)).isOne();
        assertThat(NumberMath.powMod(3, 0, 1)).isZero();                                    // everything is 0 mod 1
        assertThat(NumberMath.powMod(0, 0, 7)).isOne();
        assertThat(NumberMath.powMod(-2, 3, 5)).isEqualTo(2);                               // -8 mod 5
        assertThat(NumberMath.powMod(2, Long.MAX_VALUE, 1_000_000_007))
                .isEqualTo(BigInteger.TWO.modPow(BigInteger.valueOf(Long.MAX_VALUE), BigInteger.valueOf(1_000_000_007)).longValueExact());
        assertThatIllegalArgumentException().isThrownBy(() -> NumberMath.powMod(2, -1, 7));
        assertThatIllegalArgumentException().isThrownBy(() -> NumberMath.powMod(2, Integer.MIN_VALUE, 7));
        assertThatIllegalArgumentException().isThrownBy(() -> NumberMath.powMod(2, 3, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> NumberMath.powMod(2, 3, NumberMath.MAX_MODULUS + 1));
        long m = NumberMath.MAX_MODULUS;                                                    // the largest remainder, squared
        assertThat(NumberMath.powMod(m - 1, 2, m))
                .isEqualTo(BigInteger.valueOf(m - 1).modPow(BigInteger.TWO, BigInteger.valueOf(m)).longValueExact());
        assertThat(Math.multiplyExact(m - 1, m - 1)).isPositive();                          // (m - 1)² fits in a long
        assertThatThrownBy(() -> Math.multiplyExact(m, m)).isInstanceOf(ArithmeticException.class);   // m² would not

        Random random = new Random(206);
        for (int round = 0; round < 2_000; round++) {
            long base = random.nextLong();
            long exp = random.nextLong() >>> 1;
            long mod = 1 + Math.floorMod(random.nextLong(), NumberMath.MAX_MODULUS);
            long expected = BigInteger.valueOf(base).modPow(BigInteger.valueOf(exp), BigInteger.valueOf(mod)).longValueExact();
            assertThat(NumberMath.powMod(base, exp, mod)).isEqualTo(expected);
        }
    }
}
