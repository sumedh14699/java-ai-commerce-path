package dev.commercepath.data.jpa;

import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.EnableTransactionManagement;

// region config
/**
 * Hibernate as the JPA provider, a JPA transaction manager and Spring Data repositories, set up by hand. Spring
 * Boot's JPA starter creates the same kinds of bean from properties. The three Hibernate settings are this
 * example's own choices, not Boot defaults. The application supplies the DataSource.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(basePackageClasses = OrderRepository.class)
@EnableTransactionManagement
public class JpaConfig {

    @Bean
    LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan(ShopOrder.class.getPackageName());
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", "create",            // the examples start from an empty database
                "hibernate.generate_statistics", "true",       // so the tests can count SQL statements
                "hibernate.query.fail_on_pagination_over_collection_fetch", "true"));   // never page in memory
        return factory;
    }

    @Bean
    JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
// endregion config
