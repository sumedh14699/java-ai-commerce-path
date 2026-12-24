package dev.commercepath.dsa.bitsmath;

import java.util.OptionalInt;

/**
 * The maths that interviews ask for most: greatest common divisor, digits without overflow, and
 * powers by squaring. Each one has an edge where Java's fixed-size numbers bite.
 */
public final class NumberMath {

    /**
     * The largest modulus that is safe: remainders go up to m - 1, and (m - 1)² still fits in a
     * long when m is at most this.
     */
    public static final long MAX_MODULUS = 3_037_000_500L;

    private NumberMath() {
    }

    // region gcd
    /** Euclid: gcd(a, b) = gcd(b, a mod b), until b is 0. O(log min(a, b)) rounds. */
    public static long gcd(long a, long b) {
        a = Math.absExact(a);                           // Math.abs(Long.MIN_VALUE) is still negative
        b = Math.absExact(b);
        while (b != 0) {
            long r = a % b;
            a = b;
            b = r;
        }
        return a;
    }

    /** Divide before multiplying, so the result overflows only when the answer itself does. */
    public static long lcm(long a, long b) {
        if (a == 0 || b == 0) {
            return 0;
        }
        return Math.multiplyExact(Math.absExact(a) / gcd(a, b), Math.absExact(b));
    }
    // endregion gcd

    // region reverse
    /** The digits of x in reverse order, keeping the sign, or empty if that does not fit in an int. */
    public static OptionalInt reverseDigits(int x) {
        int r = 0;
        while (x != 0) {
            int digit = x % 10;                         // negative when x is negative
            if (r > Integer.MAX_VALUE / 10 || r == Integer.MAX_VALUE / 10 && digit > 7
                    || r < Integer.MIN_VALUE / 10 || r == Integer.MIN_VALUE / 10 && digit < -8) {
                return OptionalInt.empty();             // r * 10 + digit would overflow: check first
            }
            r = r * 10 + digit;
            x /= 10;
        }
        return OptionalInt.of(r);
    }
    // endregion reverse

    // region power
    /** base^exp mod m by squaring: O(log exp) multiplications instead of exp. */
    public static long powMod(long base, long exp, long mod) {
        if (exp < 0) {
            throw new IllegalArgumentException("The exponent must not be negative: " + exp);
        }
        if (mod <= 0 || mod > MAX_MODULUS) {
            throw new IllegalArgumentException("The modulus must be from 1 to " + MAX_MODULUS + ": " + mod);
        }
        long result = 1 % mod;
        long square = Math.floorMod(base, mod);         // % would leave a negative base negative
        while (exp > 0) {
            if ((exp & 1) == 1) {
                result = result * square % mod;         // this bit of exp is set: multiply it in
            }
            square = square * square % mod;
            exp >>= 1;
        }
        return result;
    }
    // endregion power
}
