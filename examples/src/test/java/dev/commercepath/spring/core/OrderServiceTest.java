package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class OrderServiceTest {

    // region setup
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement   // wraps beans that have @Transactional methods in a proxy
    static class TxConfig {
        @Bean
        RecordingTransactionManager transactionManager() {
            return new RecordingTransactionManager();
        }

        @Bean
        OrderService orderService() {
            return new OrderService();
        }
    }
    // endregion setup

    // region proxy
    @Test
    void theBeanIsAProxyThatStartsTheTransaction() {
        try (var context = new AnnotationConfigApplicationContext(TxConfig.class)) {
            OrderService orders = context.getBean(OrderService.class);
            RecordingTransactionManager tx = context.getBean(RecordingTransactionManager.class);

            orders.place("o-1");

            assertThat(AopUtils.isCglibProxy(orders)).isTrue();   // a generated subclass of OrderService
            assertThat(orders.getClass().getName()).contains("$$SpringCGLIB$$");
            assertThat(tx.events()).containsExactly("begin place", "commit");
        }
    }
    // endregion proxy

    // region batch
    @Test
    void callsInsideATransactionalMethodJoinItsTransaction() {
        try (var context = new AnnotationConfigApplicationContext(TxConfig.class)) {
            OrderService orders = context.getBean(OrderService.class);
            RecordingTransactionManager tx = context.getBean(RecordingTransactionManager.class);

            orders.placeBatch(List.of("o-1", "o-2", "o-3"));

            assertThat(tx.events()).containsExactly("begin placeBatch", "commit");   // one, not four
            assertThat(orders.placed()).containsExactly("o-1", "o-2", "o-3");
        }
    }
    // endregion batch
}
