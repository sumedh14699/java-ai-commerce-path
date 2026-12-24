package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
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

    // region paged-fetch-test
    @Test
    void pagingAJoinFetchFailsInsteadOfPagingInMemory() {
        assertThatThrownBy(() -> jpa.tx.execute(status ->
                jpa.orders.findPageWithLines("c-42", PageRequest.of(0, 2))))
                .hasStackTraceContaining("fail_on_pagination_over_collection_fetch");
    }
    // endregion paged-fetch-test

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
}
