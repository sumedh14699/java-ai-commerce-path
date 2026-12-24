package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import javax.sql.DataSource;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JpaPitfallsTest {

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

    // region lazy
    @Test
    void lazyLinesCannotBeReadAfterTheTransactionEnds() {
        ShopOrder order = jpa.tx.execute(status -> jpa.orders.findByCustomerOrderById("c-42").getFirst());

        assertThatThrownBy(() -> order.getLines().size()).isInstanceOf(LazyInitializationException.class);
    }
    // endregion lazy

    // region dirty-checking
    @Test
    void aChangedEntityIsSavedAtCommitWithoutCallingSave() {
        long statements = jpa.statements(() -> {
            Product shoe = jpa.products.findById(1L).orElseThrow();
            shoe.setPricePaise(shoe.getPricePaise() + 1);   // no save(): Hibernate notices the change
        });

        long price = jpa.tx.execute(status -> jpa.products.findById(1L).orElseThrow().getPricePaise());
        assertThat(price).isEqualTo(100_01);
        assertThat(statements).isEqualTo(2);                // the select, then an update at commit
        assertThat(jpa.statistics.getEntityUpdateCount()).isEqualTo(1);
    }
    // endregion dirty-checking

    // region assigned-id
    @Test
    void savingANewOrderWithAnAssignedIdReadsItFirst(TestInfo info) {
        long statements = jpa.statements(() -> jpa.orders.save(new ShopOrder(99, "c-9")));
        System.out.println("STATEMENTS " + info.getDisplayName() + " " + statements);

        // The id is set and ShopOrder has no @Version, so Spring Data thinks it may exist and calls merge():
        assertThat(statements).isEqualTo(2);   // a SELECT that looks for order 99, then the INSERT
    }
    // endregion assigned-id

    // region jdbc-flush
    @Test
    void plainSqlInTheSameTransactionSeesAChangeOnlyAfterAFlush() {
        JdbcTemplate jdbc = new JdbcTemplate(jpa.context.getBean(DataSource.class));
        String price = "SELECT price_paise FROM products WHERE id = 3";

        List<Long> seen = jpa.tx.execute(status -> {
            Product product = jpa.products.findById(3L).orElseThrow();
            product.setPricePaise(350_00);                       // held in the persistence context
            Long before = jdbc.queryForObject(price, Long.class);
            jpa.products.flush();                                // send the UPDATE now, inside the transaction
            Long after = jdbc.queryForObject(price, Long.class);
            return List.of(before, after);
        });

        assertThat(seen).containsExactly(300_00L, 350_00L);   // the same connection: it sees the flushed UPDATE
    }
    // endregion jdbc-flush
}
