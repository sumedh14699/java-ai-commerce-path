package dev.commercepath.commerce.pricing;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;

/** Every price a SKU has had or will have, each for a customer group or for everyone, and for a stretch of time. */
public final class PriceList {

    /** The shop trades on India's calendar: "25 December" starts at midnight in India, not in London. */
    public static final ZoneId SHOP_ZONE = ZoneId.of("Asia/Kolkata");

    // region price
    /**
     * A price in force from {@code from} until just before {@code until}. A null
     * {@code until} means "until replaced", and a null {@code group} means
     * everyone.
     */
    public record Price(String sku, String group, long paise, Instant from, Instant until) {

        public Price {
            Objects.requireNonNull(sku);
            Objects.requireNonNull(from);
            if (paise <= 0) {
                throw new IllegalArgumentException(sku + ": a price must be more than zero, not " + paise);
            }
            if (until != null && !until.isAfter(from)) {
                throw new IllegalArgumentException(sku + ": a price must end after it starts");
            }
        }

        /** A price for whole days on the shop's calendar, the last day included. */
        public static Price forDays(String sku, String group, long paise, LocalDate firstDay, LocalDate lastDay) {
            return new Price(sku, group, paise, firstDay.atStartOfDay(SHOP_ZONE).toInstant(),
                    lastDay.plusDays(1).atStartOfDay(SHOP_ZONE).toInstant());
        }

        boolean inForceAt(Instant at) {
            return !at.isBefore(from) && (until == null || at.isBefore(until));
        }

        boolean isFor(Set<String> groups) {
            return group == null || groups.contains(group);
        }
    }
    // endregion price

    private final Map<String, List<Price>> bySku;

    public PriceList(List<Price> prices) {
        bySku = prices.stream().collect(Collectors.groupingBy(Price::sku, Collectors.toUnmodifiableList()));
    }

    // region lookup
    /**
     * The lowest price this customer qualifies for at this moment. Empty when no
     * price is in force: the SKU cannot be sold, and nobody may treat "no price" as
     * zero.
     */
    public OptionalLong priceOf(String sku, Set<String> customerGroups, Instant at) {
        return bySku.getOrDefault(sku, List.of()).stream()
                .filter(price -> price.inForceAt(at) && price.isFor(customerGroups))
                .mapToLong(Price::paise)
                .min();
    }
    // endregion lookup
}
