package dev.commercepath.ai.basics;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

/**
 * Stops model calls for the rest of the day once a day's spending reaches a limit. The day is the local calendar
 * day of the clock's zone, such as Asia/Kolkata, so the limit resets at local midnight.
 */
public final class DailySpendLimit {

    /** Thrown before a call when the day's limit is already reached. */
    public static final class LimitReached extends RuntimeException {

        private static final long serialVersionUID = 1L;

        LimitReached(LocalDate day, BigDecimal spent) {
            super("Spent $" + spent + " on " + day + ", which reaches the daily limit");
        }
    }

    // region limit
    private final BigDecimal limitUsd;
    private final Clock clock;
    private LocalDate day;
    private BigDecimal spent = BigDecimal.ZERO;

    public DailySpendLimit(BigDecimal limitUsd, Clock clock) {
        this.limitUsd = limitUsd;
        this.clock = clock;
    }

    /** Call before each model call. Soft limit: calls already in flight can each add one more call's cost. */
    public synchronized void check() {
        startNewDayIfNeeded();
        if (spent.compareTo(limitUsd) >= 0) {
            throw new LimitReached(day, spent);
        }
    }

    /** Call after each model call, with the cost of the tokens it reported. */
    public synchronized void record(BigDecimal costUsd) {
        startNewDayIfNeeded();
        spent = spent.add(costUsd);
    }

    public synchronized BigDecimal spentToday() {
        startNewDayIfNeeded();
        return spent;
    }

    private void startNewDayIfNeeded() {
        LocalDate today = LocalDate.now(clock); // the zone's calendar date, not the UTC one
        if (!today.equals(day)) {
            day = today;
            spent = BigDecimal.ZERO;
        }
    }
    // endregion limit
}
