package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.data.jpa.OrderReports.BiggestOrder;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class OrderReportsTest {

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

    // region report-test
    @Test
    void theReportReadsTheTablesThatJpaWrote() {
        OrderReports reports = new OrderReports(new JdbcTemplate(jpa.context.getBean(DataSource.class)));

        assertThat(reports.biggestOrderPerCustomer()).containsExactly(
                new BiggestOrder("c-42", 2, 2_600_00),    // a tie with order 7, settled by the id
                new BiggestOrder("c-77", 12, 2_600_00));
    }
    // endregion report-test
}
