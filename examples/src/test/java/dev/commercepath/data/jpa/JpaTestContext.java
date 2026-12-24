package dev.commercepath.data.jpa;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

// region test-context
/** Starts JpaConfig against a container, fills it with a small shop, and counts SQL statements. */
final class JpaTestContext implements AutoCloseable {

    final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    final OrderRepository orders;
    final ProductRepository products;
    final TransactionTemplate tx;
    final Statistics statistics;

    JpaTestContext(PostgreSQLContainer postgres) {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        context.registerBean(DataSource.class, () -> dataSource);
        context.register(JpaConfig.class);
        context.refresh();
        orders = context.getBean(OrderRepository.class);
        products = context.getBean(ProductRepository.class);
        tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        statistics = context.getBean(EntityManagerFactory.class).unwrap(SessionFactory.class).getStatistics();
    }

    /** Five products; ten orders for c-42 and three for c-77, each with three lines. */
    void seed() {
        tx.executeWithoutResult(status -> {
            for (long id = 1; id <= 5; id++) {
                products.save(new Product(id, "SKU-" + id, id * 100_00));
            }
            for (long id = 1; id <= 13; id++) {
                ShopOrder order = new ShopOrder(id, id <= 10 ? "c-42" : "c-77");
                for (long line = 0; line < 3; line++) {
                    order.add(products.getReferenceById(1 + (id + line) % 5), (int) line + 1);
                }
                orders.save(order);
            }
        });
    }

    /** Runs the work in one transaction and returns how many SQL statements Hibernate prepared for it. */
    long statements(Runnable work) {
        statistics.clear();
        tx.executeWithoutResult(status -> work.run());
        return statistics.getPrepareStatementCount();
    }

    @Override
    public void close() {
        context.close();
    }
}
// endregion test-context
