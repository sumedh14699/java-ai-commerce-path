package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class ProductTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static JpaTestContext jpa;

    @BeforeAll
    static void start() {
        jpa = new JpaTestContext(POSTGRES);
    }

    @AfterAll
    static void stop() {
        jpa.close();
    }

    // region new
    @Test
    void aNewProductHasNoVersionUntilItIsSaved() {
        Product cap = new Product(5, "CAP-3", 499_00);
        assertThat(cap.getVersion()).isNull();

        long statements = jpa.statements(() -> jpa.products.save(cap));

        assertThat(statements).isEqualTo(1);   // a null version tells Spring Data it is new: just the INSERT
        Long saved = jpa.tx.execute(status -> jpa.products.findById(5L).orElseThrow().getVersion());
        assertThat(saved).isZero();
    }
    // endregion new

    // region version
    @Test
    void aStaleCopyCannotOverwriteANewerChange() {
        jpa.tx.executeWithoutResult(status -> jpa.products.save(new Product(1, "RUN-9", 3_999_00)));
        Product formCopy = jpa.tx.execute(status -> jpa.products.findById(1L).orElseThrow());   // version 0

        jpa.tx.executeWithoutResult(status ->                                      // a sale starts: version 1
                jpa.products.findById(1L).orElseThrow().setPricePaise(3_499_00));

        formCopy.setPricePaise(4_299_00);                                          // an edit made on version 0
        assertThatThrownBy(() -> jpa.tx.executeWithoutResult(status -> jpa.products.save(formCopy)))
                .isInstanceOf(OptimisticLockingFailureException.class);

        long price = jpa.tx.execute(status -> jpa.products.findById(1L).orElseThrow().getPricePaise());
        assertThat(price).isEqualTo(3_499_00);                                     // the sale price stands
    }
    // endregion version
}
