package dev.commercepath.ai.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DailySpendLimitTest {

    /** A clock in India that the test moves by hand. */
    static final class IndiaClock extends Clock {

        private Instant now;

        IndiaClock(String instant) {
            now = Instant.parse(instant);
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Asia/Kolkata");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }

    // region limit-test
    @Test
    void stopsCallsForTheRestOfTheDayAndStartsAgainAtLocalMidnight() {
        IndiaClock clock = new IndiaClock("2026-12-24T18:00:00Z"); // 11:30 pm in India
        DailySpendLimit limit = new DailySpendLimit(new BigDecimal("1.00"), clock);

        limit.check();
        limit.record(new BigDecimal("0.60"));
        limit.check();
        limit.record(new BigDecimal("0.50")); // the call that was already allowed goes over

        assertThatThrownBy(limit::check).isInstanceOf(DailySpendLimit.LimitReached.class);

        clock.advance(Duration.ofMinutes(45)); // 12:15 am in India, on the 25th
        assertThatCode(limit::check).doesNotThrowAnyException();
        assertThat(limit.spentToday()).isZero();

        // A limit keyed on the UTC date would still say the 24th, and block calls until 5:30 am in India.
        assertThat(LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)).isEqualTo("2026-12-24");
    }
    // endregion limit-test
}
