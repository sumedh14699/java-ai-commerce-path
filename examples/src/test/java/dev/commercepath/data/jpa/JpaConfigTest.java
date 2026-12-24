package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JpaConfigTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static JpaTestContext jpa;
    static JdbcTemplate jdbc;

    @BeforeAll
    static void start() {
        jpa = new JpaTestContext(POSTGRES);
        jdbc = new JdbcTemplate(jpa.context.getBean(DataSource.class));
    }

    @AfterAll
    static void stop() {
        jpa.close();
    }

    @Test
    void theRepositoryIsAnImplementationSpringDataGenerated() {
        assertThat(AopUtils.isAopProxy(jpa.orders)).isTrue();
        assertThat(jpa.orders.count()).isZero();
    }

    // region schema
    @Test
    void hibernateCreatedTheTablesButNoIndexOnTheForeignKeys() {
        List<String> indexes = jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE tablename = 'order_lines' ORDER BY indexname", String.class);
        List<String> constraints = jdbc.queryForList("""
                SELECT contype::text || ' ' || pg_get_constraintdef(oid) FROM pg_constraint
                WHERE conrelid = 'order_lines'::regclass ORDER BY 1
                """, String.class);
        System.out.println("SCHEMA order_lines indexes " + indexes + " constraints " + constraints);

        assertThat(indexes).containsExactly("order_lines_pkey");   // order_id and product_id have no index
        assertThat(constraints).anyMatch(c -> c.startsWith("f FOREIGN KEY (order_id)"))
                .anyMatch(c -> c.startsWith("f FOREIGN KEY (product_id)"));
    }
    // endregion schema
}
