package dev.commercepath.data.tx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.UnexpectedRollbackException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class OrderFlowTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static AnnotationConfigApplicationContext context;
    static OrderFlow.Checkout checkout;
    static JdbcTemplate jdbc;

    // region context
    @BeforeAll
    static void start() throws SQLException {
        PGSimpleDataSource dataSource = Db.dataSource(POSTGRES);
        Db.run(dataSource, OrderFlow.SCHEMA);
        context = new AnnotationConfigApplicationContext();
        context.registerBean(DataSource.class, () -> dataSource);
        context.register(OrderFlow.Config.class);
        context.refresh();
        checkout = context.getBean(OrderFlow.Checkout.class);
        jdbc = context.getBean(JdbcTemplate.class);
    }
    // endregion context

    @AfterAll
    static void stop() {
        context.close();
    }

    @BeforeEach
    void empty() {
        jdbc.execute("TRUNCATE flow_orders, flow_audit, flow_points");
    }

    List<String> rows(String sql) {
        return jdbc.queryForList(sql, String.class);
    }

    // region requires-new
    @Test
    void theAuditRecordSurvivesTheOrdersRollback() {
        assertThatThrownBy(() -> checkout.place("o-1", true)).hasMessage("payment declined");

        assertThat(rows("SELECT id FROM flow_orders")).isEmpty();                                      // rolled back
        assertThat(rows("SELECT order_id || ' ' || event FROM flow_audit")).containsExactly("o-1 payment attempted");
    }
    // endregion requires-new

    @Test
    void aSuccessfulOrderKeepsBoth() {
        checkout.place("o-2", false);

        assertThat(rows("SELECT id FROM flow_orders")).containsExactly("o-2");
        assertThat(rows("SELECT order_id FROM flow_audit")).containsExactly("o-2");
    }

    // region rollback-only
    @Test
    void catchingAJoinedMethodsExceptionStillRollsEverythingBack() {
        assertThatThrownBy(() -> checkout.placeIgnoringPointsFailure("o-3", 5_000))
                .isInstanceOf(UnexpectedRollbackException.class)
                .hasMessageContaining("rollback-only");

        assertThat(rows("SELECT id FROM flow_orders")).isEmpty();       // the order went too
        assertThat(rows("SELECT order_id FROM flow_points")).isEmpty();
    }
    // endregion rollback-only

    @Test
    void withValidPointsBothAreSaved() {
        checkout.placeIgnoringPointsFailure("o-4", 50);

        assertThat(rows("SELECT id FROM flow_orders")).containsExactly("o-4");
        assertThat(rows("SELECT order_id FROM flow_points")).containsExactly("o-4");
    }
}
