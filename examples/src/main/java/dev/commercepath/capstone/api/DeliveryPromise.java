package dev.commercepath.capstone.api;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Set;

/**
 * The date an order placed now will arrive. "By Friday" is checked against this answer, so it is the shop's
 * promise, worked out by code from the shop's own rules, never a guess by the model.
 */
public final class DeliveryPromise {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    // region rules
    /**
     * cutOff: orders after this time, India time, leave the next working day.
     * transitDays: working days on the road, by delivery zone.
     * holidays: days the warehouse and the courier do not work. Nor do Sundays.
     */
    public record Rules(LocalTime cutOff, Map<String, Integer> transitDays,
            Set<LocalDate> holidays) {

        public Rules {
            transitDays = Map.copyOf(transitDays);
            holidays = Set.copyOf(holidays);
        }
    }
    // endregion rules

    private DeliveryPromise() {
    }

    // region promise
    public static LocalDate deliveredBy(Instant orderedAt, String zone,
            Rules rules) {
        Integer transit = rules.transitDays().get(zone);
        if (transit == null) {
            throw new IllegalArgumentException("the shop does not deliver to zone "
                    + zone);
        }
        ZonedDateTime local = orderedAt.atZone(INDIA);   // never the server's zone
        LocalDate dispatch = local.toLocalDate();
        if (!local.toLocalTime().isBefore(rules.cutOff())) {
            dispatch = dispatch.plusDays(1);
        }
        dispatch = workingDayFrom(dispatch, rules);
        LocalDate arrives = dispatch;
        for (int day = 0; day < transit; day++) {
            arrives = workingDayFrom(arrives.plusDays(1), rules);
        }
        return arrives;
    }

    /** The day itself if it is a working day, or the next one that is. */
    private static LocalDate workingDayFrom(LocalDate day, Rules rules) {
        while (day.getDayOfWeek() == DayOfWeek.SUNDAY
                || rules.holidays().contains(day)) {
            day = day.plusDays(1);
        }
        return day;
    }
    // endregion promise
}
