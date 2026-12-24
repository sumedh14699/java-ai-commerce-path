package dev.commercepath.java.streams;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.reducing;
import static java.util.stream.Collectors.summingLong;
import static java.util.stream.Collectors.teeing;
import static java.util.stream.Collectors.toMap;

import dev.commercepath.java.streams.Order.Change;
import dev.commercepath.java.streams.Order.Status;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.BinaryOperator;
import java.util.function.Function;

/** Reports over a day's orders, written with streams, plus one job that suits a loop better. */
public final class SalesReport {

    private SalesReport() {}

    // region revenue
    public static long revenuePaise(List<Order> orders) {
        return orders.stream()
                .filter(Order::isSale)
                .mapToLong(Order::totalPaise)
                .reduce(0L, Math::addExact);   // sum() would wrap round silently on overflow
    }
    // endregion revenue

    // region by-status
    /** An EnumMap keeps the statuses in declaration order, and leaves out the ones with no orders. */
    public static Map<Status, Long> countByStatus(List<Order> orders) {
        return orders.stream()
                .collect(groupingBy(Order::status, () -> new EnumMap<>(Status.class), counting()));
    }

    /** groupingBy with a TreeMap factory gives the days in order; the default map has no order. */
    public static SortedMap<LocalDate, Long> revenueByDay(List<Order> orders) {
        return orders.stream()
                .filter(Order::isSale)
                .collect(groupingBy(Order::placedOn, TreeMap::new,
                        reducing(0L, Order::totalPaise, Math::addExact)));
    }
    // endregion by-status

    // region summary
    public record Summary(long sales, long revenuePaise) {
        public long averagePaise() {
            return sales == 0 ? 0 : revenuePaise / sales;
        }
    }

    /** teeing sends each element to two collectors in one pass, then combines the two results. */
    public static Summary summary(List<Order> orders) {
        return orders.stream()
                .filter(Order::isSale)
                .collect(teeing(
                        counting(),
                        reducing(0L, Order::totalPaise, Math::addExact),
                        Summary::new));
    }
    // endregion summary

    // region top-skus
    /** The most units sold, ties broken by SKU so the answer never depends on map order. */
    public static List<String> topSkus(List<Order> orders, int n) {
        Map<String, Long> unitsBySku = orders.stream()
                .filter(Order::isSale)
                .flatMap(order -> order.lines().stream())
                .collect(groupingBy(Order.Line::sku, summingLong(Order.Line::quantity)));
        return unitsBySku.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(n)
                .map(Map.Entry::getKey)
                .toList();
    }
    // endregion top-skus

    // region top-skus-loop
    /** The same job as topSkus, as loops. Both are tested to give the same answer. */
    public static List<String> topSkusWithLoops(List<Order> orders, int n) {
        Map<String, Long> unitsBySku = new HashMap<>();
        for (Order order : orders) {
            if (!order.isSale()) {
                continue;
            }
            for (Order.Line line : order.lines()) {
                unitsBySku.merge(line.sku(), (long) line.quantity(), Long::sum);
            }
        }
        List<Map.Entry<String, Long>> entries = new ArrayList<>(unitsBySku.entrySet());
        entries.sort(Map.Entry.<String, Long>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        List<String> top = new ArrayList<>();
        for (int i = 0; i < Math.min(n, entries.size()); i++) {
            top.add(entries.get(i).getKey());
        }
        return List.copyOf(top);
    }
    // endregion top-skus-loop

    // region latest-status
    /**
     * The newest change for each order. toMap throws on a repeated key unless it is given a
     * merge function; this one keeps the later change, and on equal times the later status.
     */
    public static SortedMap<String, Change> latestChange(List<Change> changes) {
        BinaryOperator<Change> later = BinaryOperator.maxBy(
                Comparator.comparing(Change::at).thenComparing(Change::status));
        return changes.stream()
                .collect(toMap(Change::orderId, Function.identity(), later, TreeMap::new));
    }
    // endregion latest-status

    // region within-cap
    /**
     * Orders to send to a courier whose daily limit is capPaise, taken in the order given.
     * It stops at the first order that does not fit. The running total is state carried from
     * one element to the next, and the loop exits early: both are plain in a loop and awkward
     * in a stream.
     */
    public static List<Order> firstOrdersWithinCap(List<Order> orders, long capPaise) {
        List<Order> chosen = new ArrayList<>();
        long total = 0;
        for (Order order : orders) {
            long next = Math.addExact(total, order.totalPaise());
            if (next > capPaise) {
                break;
            }
            total = next;
            chosen.add(order);
        }
        return List.copyOf(chosen);
    }
    // endregion within-cap
}
