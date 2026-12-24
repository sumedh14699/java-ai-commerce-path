package dev.commercepath.design.method;

import java.time.Duration;

/** Back-of-envelope arithmetic for a design. Each method is one line, named so the reasoning can be read aloud. */
public final class Estimate {

    static final int SECONDS_PER_DAY = 86_400;

    private Estimate() {}

    // region rates
    /** A daily count spread evenly over the day. Real traffic is never even: see peak. */
    public static double perSecond(long perDay) {
        return perDay / (double) SECONDS_PER_DAY;
    }

    /** The busiest hour's rate, given how many times busier it is than the average. */
    public static double peak(double averagePerSecond, double peakFactor) {
        return averagePerSecond * peakFactor;
    }
    // endregion rates

    // region storage
    public static double gigabytesPerYear(long recordsPerDay, int bytesEach) {
        return recordsPerDay * (double) bytesEach * 365 / 1_000_000_000;
    }
    // endregion storage

    // region little
    /** Little's law: the number of requests inside at once = arrival rate × the time each one stays inside. */
    public static double inFlight(double perSecond, Duration timeInside) {
        return perSecond * seconds(timeInside);
    }

    /** The same law turned around: the most a fixed number of workers can finish per second. */
    public static double maxPerSecond(int workers, Duration timeEach) {
        return workers / seconds(timeEach);
    }
    // endregion little

    private static double seconds(Duration duration) {
        return duration.toNanos() / 1_000_000_000.0;
    }
}
