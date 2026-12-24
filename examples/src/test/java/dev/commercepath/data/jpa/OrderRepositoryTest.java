package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class OrderRepositoryTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static JpaTestContext jpa;

    @BeforeAll
    static void start() {
        jpa = new JpaTestContext(POSTGRES);
        jpa.seed();
    }

    @AfterAll
    static void stop() {
        jpa.close();
    }

    /** Loads c-42's orders with the given query, adds up every line, and reports the statement count. */
    long statementsToTotal(Function<String, List<ShopOrder>> query, AtomicLong total, TestInfo info) {
        long count = jpa.statements(() -> {
            for (ShopOrder order : query.apply("c-42")) {
                total.addAndGet(order.totalPaise());   // touches each order's lines and their products
            }
        });
        System.out.println("STATEMENTS " + info.getDisplayName() + " " + count);
        return count;
    }

    // region n-plus-one
    @Test
    void touchingLazyLinesRunsAQueryForEveryOrder(TestInfo info) {
        AtomicLong total = new AtomicLong();

        long statements = statementsToTotal(jpa.orders::findByCustomerOrderById, total, info);

        assertThat(statements).isEqualTo(1 + 10 + 5);   // the orders, each order's lines, each product once
        assertThat(total).hasValue(expectedTotal());
    }
    // endregion n-plus-one

    // region one-query
    @Test
    void aJoinFetchReadsEverythingInOneQuery(TestInfo info) {
        AtomicLong total = new AtomicLong();

        assertThat(statementsToTotal(jpa.orders::findWithLinesByCustomer, total, info)).isEqualTo(1);
        assertThat(total).hasValue(expectedTotal());
    }

    @Test
    void soDoesAnEntityGraph(TestInfo info) {
        AtomicLong total = new AtomicLong();

        assertThat(statementsToTotal(jpa.orders::findGraphByCustomerOrderById, total, info)).isEqualTo(1);
        assertThat(total).hasValue(expectedTotal());
    }
    // endregion one-query

    @Test
    void theJoinFetchStillReturnsEachOrderOnce() {
        List<Long> ids = jpa.tx.execute(status ->
                jpa.orders.findWithLinesByCustomer("c-42").stream().map(ShopOrder::getId).toList());

        assertThat(ids).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L);   // not 30 rows, one per line
    }

    // region paged-fetch-test
    @Test
    void aPagedJoinFetchReturnsWholeOrdersInOneQuery(TestInfo info) {
        AtomicLong lines = new AtomicLong();
        List<Long> ids = new ArrayList<>();

        long statements = jpa.statements(() -> {
            for (ShopOrder order : jpa.orders.findPageWithLines("c-42", PageRequest.of(1, 3))) {
                ids.add(order.getId());
                lines.addAndGet(order.getLines().size());
            }
        });
        System.out.println("STATEMENTS " + info.getDisplayName() + " " + statements);

        assertThat(ids).containsExactly(4L, 5L, 6L);   // the second page of orders, not of order lines
        assertThat(lines).hasValue(9);                 // and every line of each of them
        assertThat(statements).isEqualTo(1);           // Hibernate 7.4 puts the limit in the SQL
    }
    // endregion paged-fetch-test

    // region projection-test
    @Test
    void aProjectionReadsOnlyTheNumbersInOneQuery() {
        List<OrderTotal> totals = jpa.tx.execute(status -> jpa.orders.totalsFor("c-42"));
        long statements = jpa.statements(() -> jpa.orders.totalsFor("c-42"));

        assertThat(statements).isEqualTo(1);
        assertThat(totals).hasSize(10);
        assertThat(totals.stream().mapToLong(OrderTotal::totalPaise).sum()).isEqualTo(expectedTotal());
    }
    // endregion projection-test

    /** The seed's arithmetic: order i has lines for products (i+1)%5+1 ... with quantities 1, 2 and 3. */
    static long expectedTotal() {
        long total = 0;
        for (long id = 1; id <= 10; id++) {
            for (long line = 0; line < 3; line++) {
                total += (1 + (id + line) % 5) * 100_00 * (line + 1);
            }
        }
        return total;
    }
}
