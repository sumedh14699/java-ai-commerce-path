package dev.commercepath.java.streams;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.java.streams.Order.Change;
import dev.commercepath.java.streams.Order.Line;
import dev.commercepath.java.streams.Order.Status;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SalesReportTest {

    static final LocalDate MON = LocalDate.of(2026, 12, 21);
    static final LocalDate TUE = MON.plusDays(1);

    static Order order(String id, Status status, LocalDate day, Line... lines) {
        return new Order(id, status, day, List.of(lines));
    }

    // Prices in paise: RUN-9 ₹3,499, SOCK-7 ₹199, CAP-1 ₹499.
    static final List<Order> DAY = List.of(
            order("o-1", Status.PAID, MON, new Line("RUN-9", 1, 3_499_00), new Line("SOCK-7", 2, 199_00)),
            order("o-2", Status.SHIPPED, TUE, new Line("SOCK-7", 3, 199_00)),
            order("o-3", Status.CANCELLED, TUE, new Line("RUN-9", 5, 3_499_00)),
            order("o-4", Status.PAID, TUE, new Line("CAP-1", 2, 499_00), new Line("SOCK-7", 1, 199_00)),
            order("o-5", Status.PLACED, TUE, new Line("CAP-1", 9, 499_00)));

    @Test
    void addsUpOnlyTheSales() {
        assertThat(SalesReport.revenuePaise(DAY)).isEqualTo(3_897_00 + 597_00 + 1_197_00);
        assertThat(SalesReport.revenuePaise(List.of())).isZero();
        assertThat(SalesReport.revenuePaise(List.of(DAY.get(2)))).isZero();   // one cancelled order
    }

    @Test
    void countsByStatusInDeclarationOrder() {
        Map<Status, Long> counts = SalesReport.countByStatus(DAY);
        assertThat(counts.keySet()).containsExactly(Status.PLACED, Status.PAID, Status.SHIPPED, Status.CANCELLED);
        assertThat(counts).containsEntry(Status.PAID, 2L).containsEntry(Status.PLACED, 1L);
        assertThat(SalesReport.countByStatus(List.of(DAY.get(0)))).containsOnlyKeys(Status.PAID);
        assertThat(SalesReport.countByStatus(List.of())).isEmpty();
    }

    @Test
    void groupsRevenueByDayInDateOrder() {
        assertThat(SalesReport.revenueByDay(DAY)).containsExactly(
                Map.entry(MON, 3_897_00L), Map.entry(TUE, 597_00L + 1_197_00L));
    }

    @Test
    void summarisesInOnePass() {
        assertThat(SalesReport.summary(DAY)).isEqualTo(new SalesReport.Summary(3, 5_691_00));
        assertThat(SalesReport.summary(DAY).averagePaise()).isEqualTo(1_897_00);
        assertThat(SalesReport.summary(List.of()).averagePaise()).isZero();
    }

    @Test
    void ranksSkusByUnitsWithATieBreak() {
        assertThat(SalesReport.topSkus(DAY, 2)).containsExactly("SOCK-7", "CAP-1");   // 6 socks, 2 caps, 1 shoe
        assertThat(SalesReport.topSkus(DAY, 10)).containsExactly("SOCK-7", "CAP-1", "RUN-9");
        assertThat(SalesReport.topSkus(List.of(), 3)).isEmpty();
        List<Order> tie = List.of(order("t", Status.PAID, MON, new Line("B", 2, 1), new Line("A", 2, 1)));
        assertThat(SalesReport.topSkus(tie, 2)).containsExactly("A", "B");
    }

    @Test
    void loopsAndStreamsAgreeOnRandomDays() {
        Random random = new Random(2026);
        for (int trial = 0; trial < 200; trial++) {
            List<Order> orders = new ArrayList<>();
            int orderCount = random.nextInt(30);
            for (int i = 0; i < orderCount; i++) {
                List<Line> lines = new ArrayList<>();
                int lineCount = 1 + random.nextInt(4);
                for (int j = 0; j < lineCount; j++) {
                    lines.add(new Line("SKU-" + random.nextInt(8), 1 + random.nextInt(3), 100));
                }
                orders.add(new Order("o-" + i, Status.values()[random.nextInt(4)], MON, lines));
            }
            int n = random.nextInt(6);
            assertThat(SalesReport.topSkusWithLoops(orders, n)).isEqualTo(SalesReport.topSkus(orders, n));
        }
    }

    @Test
    void keepsTheLatestChangePerOrder() {
        Instant t = Instant.parse("2026-12-24T10:00:00Z");
        List<Change> changes = List.of(
                new Change("o-2", Status.PAID, t),
                new Change("o-1", Status.PAID, t),
                new Change("o-1", Status.SHIPPED, t.plusSeconds(60)),
                new Change("o-2", Status.PLACED, t.minusSeconds(60)),   // arrived late, but older
                new Change("o-3", Status.SHIPPED, t),
                new Change("o-3", Status.PAID, t));                       // same time: the later status wins
        Map<String, Change> latest = SalesReport.latestChange(changes);
        assertThat(latest.keySet()).containsExactly("o-1", "o-2", "o-3");
        assertThat(latest.get("o-1").status()).isEqualTo(Status.SHIPPED);
        assertThat(latest.get("o-2").status()).isEqualTo(Status.PAID);
        assertThat(latest.get("o-3").status()).isEqualTo(Status.SHIPPED);
        assertThat(SalesReport.latestChange(List.of())).isEmpty();
    }

    @Test
    void stopsAtTheFirstOrderOverTheCap() {
        Order shoes = DAY.get(0);    // ₹3,897
        Order socks = DAY.get(1);    // ₹597
        Order caps = DAY.get(3);     // ₹1,197
        List<Order> ready = List.of(shoes, socks, caps);
        assertThat(SalesReport.firstOrdersWithinCap(ready, 4_000_00)).containsExactly(shoes);
        assertThat(SalesReport.firstOrdersWithinCap(ready, 4_494_00)).containsExactly(shoes, socks);   // exactly at the cap
        assertThat(SalesReport.firstOrdersWithinCap(ready, 10_000_00)).containsExactly(shoes, socks, caps);
        assertThat(SalesReport.firstOrdersWithinCap(ready, 0)).isEmpty();
        assertThat(SalesReport.firstOrdersWithinCap(List.of(), 100)).isEmpty();
        // It stops at caps, although socks, later in the list, would still fit.
        assertThat(SalesReport.firstOrdersWithinCap(List.of(shoes, caps, socks), 4_500_00)).containsExactly(shoes);
    }

    @Test
    void failsLoudlyOnOverflow() {
        Order huge = order("h", Status.PAID, MON, new Line("GOLD", 1, Long.MAX_VALUE));
        assertThatThrownBy(() -> SalesReport.revenuePaise(List.of(huge, DAY.get(0)))).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> SalesReport.summary(List.of(huge, DAY.get(0)))).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void handlesALargeDay() {
        List<Order> orders = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            orders.add(order("o-" + i, i % 10 == 0 ? Status.CANCELLED : Status.PAID, MON, new Line("SKU-" + i % 500, 1, 100_00)));
        }
        assertThat(SalesReport.revenuePaise(orders)).isEqualTo(90_000L * 100_00);
        assertThat(SalesReport.topSkus(orders, 1)).containsExactly("SKU-1");   // 0, 10, 20... are cancelled; SKU-0 loses those
    }
}
