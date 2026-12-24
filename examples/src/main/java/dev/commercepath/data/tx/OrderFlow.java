package dev.commercepath.data.tx;

import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Three small services that share one database, to show how Spring's propagation settings combine. */
public final class OrderFlow {

    private OrderFlow() {}

    public static final String SCHEMA = """
            CREATE TABLE flow_orders (id text PRIMARY KEY);
            CREATE TABLE flow_audit  (order_id text NOT NULL, event text NOT NULL);
            CREATE TABLE flow_points (order_id text NOT NULL, points int NOT NULL);
            """;

    // region audit
    public static class AuditLog {
        private final JdbcTemplate jdbc;

        public AuditLog(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        /** Its own transaction, committed when this method returns, whatever the caller does next. */
        @Transactional(propagation = Propagation.REQUIRES_NEW)
        public void record(String orderId, String event) {
            jdbc.update("INSERT INTO flow_audit VALUES (?, ?)", orderId, event);
        }
    }
    // endregion audit

    // region points
    public static class LoyaltyPoints {
        private final JdbcTemplate jdbc;

        public LoyaltyPoints(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        /** REQUIRED, the default: joins the caller's transaction, so its failure is the caller's failure. */
        @Transactional
        public void award(String orderId, int points) {
            jdbc.update("INSERT INTO flow_points VALUES (?, ?)", orderId, points);
            if (points > 1_000) {
                throw new IllegalArgumentException("too many points for one order");
            }
        }
    }
    // endregion points

    // region checkout
    public static class Checkout {
        private final JdbcTemplate jdbc;
        private final AuditLog audit;
        private final LoyaltyPoints loyalty;

        public Checkout(JdbcTemplate jdbc, AuditLog audit, LoyaltyPoints loyalty) {
            this.jdbc = jdbc;
            this.audit = audit;
            this.loyalty = loyalty;
        }

        @Transactional
        public void place(String orderId, boolean paymentFails) {
            jdbc.update("INSERT INTO flow_orders VALUES (?)", orderId);
            audit.record(orderId, "payment attempted");   // kept even if this transaction rolls back
            if (paymentFails) {
                throw new IllegalStateException("payment declined");
            }
        }

        /** Treats points as optional by catching the failure. Catching it does not clear the rollback mark. */
        @Transactional
        public void placeIgnoringPointsFailure(String orderId, int points) {
            jdbc.update("INSERT INTO flow_orders VALUES (?)", orderId);
            try {
                loyalty.award(orderId, points);
            } catch (IllegalArgumentException e) {
                // "points are optional", but the shared transaction is already marked rollback-only
            }
        }
    }
    // endregion checkout

    // region config
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    public static class Config {
        @Bean
        JdbcTransactionManager transactionManager(DataSource dataSource) {
            return new JdbcTransactionManager(dataSource);
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        AuditLog auditLog(JdbcTemplate jdbc) {
            return new AuditLog(jdbc);
        }

        @Bean
        LoyaltyPoints loyaltyPoints(JdbcTemplate jdbc) {
            return new LoyaltyPoints(jdbc);
        }

        @Bean
        Checkout checkout(JdbcTemplate jdbc, AuditLog audit, LoyaltyPoints loyalty) {
            return new Checkout(jdbc, audit, loyalty);
        }
    }
    // endregion config
}
