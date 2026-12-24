package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCurrentlyInCreationException;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Scope;

class SpringCorePitfallsTest {

    // region self-call
    @Test
    void aCallOnThisSkipsTheProxySoNoTransactionStarts() {
        try (var context = new AnnotationConfigApplicationContext(OrderServiceTest.TxConfig.class)) {
            OrderService orders = context.getBean(OrderService.class);
            RecordingTransactionManager tx = context.getBean(RecordingTransactionManager.class);

            orders.placeEach(List.of("o-1", "o-2"));

            assertThat(orders.placed()).containsExactly("o-1", "o-2");   // the work happened...
            assertThat(tx.events()).isEmpty();                            // ...with no transaction at all
        }
    }
    // endregion self-call

    // region checked
    @Test
    void aCheckedExceptionCommitsUnlessYouSayOtherwise() {
        try (var context = new AnnotationConfigApplicationContext(OrderServiceTest.TxConfig.class)) {
            OrderService orders = context.getBean(OrderService.class);
            RecordingTransactionManager tx = context.getBean(RecordingTransactionManager.class);

            assertThatThrownBy(() -> orders.placeThenFail("o-1", new IllegalStateException("payment declined")))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> orders.placeThenFail("o-2", new IOException("gateway timed out")))
                    .isInstanceOf(IOException.class);
            assertThatThrownBy(() -> orders.placeThenFailSafely("o-3", new IOException("gateway timed out")))
                    .isInstanceOf(IOException.class);

            assertThat(tx.events()).containsExactly(
                    "begin placeThenFail", "rollback",         // RuntimeException: rolled back
                    "begin placeThenFail", "commit",           // checked exception: committed
                    "begin placeThenFailSafely", "rollback");  // rollbackFor = Exception.class
        }
    }
    // endregion checked

    // region final
    @Test
    void aFinalMethodRunsOnTheEmptyProxyObject() {
        try (var context = new AnnotationConfigApplicationContext(OrderServiceTest.TxConfig.class)) {
            OrderService orders = context.getBean(OrderService.class);
            orders.place("o-1");

            // The proxy is a subclass created without running OrderService's constructor or field
            // initialisers. It cannot override a final method, so the call reads the proxy's own field,
            // which is null, instead of the real object's list.
            assertThatThrownBy(orders::placedCount).isInstanceOf(NullPointerException.class);
        }
    }
    // endregion final

    // region prototype
    static final AtomicInteger BASKETS = new AtomicInteger();

    /** A new one for every request of the bean. */
    static class Basket {
        final int number = BASKETS.incrementAndGet();
    }

    /** A singleton that takes a Basket directly, and one that asks for a new one when it needs it. */
    record OneBasketPage(Basket basket) {}

    record FreshBasketPage(ObjectProvider<Basket> baskets) {
        Basket basket() {
            return baskets.getObject();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class BasketConfig {
        @Bean
        @Scope("prototype")
        Basket basket() {
            return new Basket();
        }

        @Bean
        OneBasketPage oneBasketPage(Basket basket) {
            return new OneBasketPage(basket);
        }

        @Bean
        FreshBasketPage freshBasketPage(ObjectProvider<Basket> baskets) {
            return new FreshBasketPage(baskets);
        }
    }

    @Test
    void aPrototypeInjectedIntoASingletonIsCreatedOnlyOnce() {
        try (var context = new AnnotationConfigApplicationContext(BasketConfig.class)) {
            OneBasketPage one = context.getBean(OneBasketPage.class);
            FreshBasketPage fresh = context.getBean(FreshBasketPage.class);

            assertThat(one.basket()).isSameAs(one.basket());              // every shopper shares it
            assertThat(fresh.basket()).isNotSameAs(fresh.basket());       // a new one each time
        }
    }
    // endregion prototype

    // region cycle
    static class Cart {
        Cart(Inventory inventory) {}
    }

    static class Inventory {
        Inventory(Cart cart) {}
    }

    @Test
    void twoConstructorsThatNeedEachOtherStopTheStartup() {
        assertThatThrownBy(() -> new AnnotationConfigApplicationContext(Cart.class, Inventory.class))
                .hasRootCauseInstanceOf(BeanCurrentlyInCreationException.class);
    }
    // endregion cycle

    // region two-candidates
    @Configuration(proxyBeanMethods = false)
    static class TwoPriceLists {
        @Bean
        CartPricer.PriceList retailPrices() {
            return sku -> 3_999_00L;
        }

        @Bean
        CartPricer.PriceList wholesalePrices() {
            return sku -> 3_200_00L;
        }

        @Bean
        CartPricer.Discounts noDiscount() {
            return subtotal -> 0;
        }

        @Bean
        CartPricer cartPricer(CartPricer.PriceList prices, CartPricer.Discounts discounts) {
            return new CartPricer(prices, discounts);
        }
    }

    @Test
    void twoBeansOfTheSameTypeAndNoWayToChooseStopTheStartup() {
        assertThatThrownBy(() -> new AnnotationConfigApplicationContext(TwoPriceLists.class))
                .hasRootCauseInstanceOf(NoUniqueBeanDefinitionException.class)
                .rootCause().hasMessageContaining("retailPrices").hasMessageContaining("wholesalePrices");
    }
    // endregion two-candidates

    // region primary
    @Configuration(proxyBeanMethods = false)
    static class RetailIsPrimary {
        @Bean
        @Primary   // the default when a single PriceList is asked for
        CartPricer.PriceList retailPrices() {
            return sku -> 3_999_00L;
        }

        @Bean
        CartPricer.PriceList wholesalePrices() {
            return sku -> 3_200_00L;
        }

        @Bean
        CartPricer.Discounts noDiscount() {
            return subtotal -> 0;
        }

        @Bean
        CartPricer cartPricer(CartPricer.PriceList prices, CartPricer.Discounts discounts) {
            return new CartPricer(prices, discounts);
        }

        @Bean
        CartPricer wholesalePricer(@Qualifier("wholesalePrices") CartPricer.PriceList prices,
                                   CartPricer.Discounts discounts) {
            return new CartPricer(prices, discounts);   // a named choice overrides @Primary
        }
    }

    @Test
    void primaryAndQualifierSayWhichOneToUse() {
        try (var context = new AnnotationConfigApplicationContext(RetailIsPrimary.class)) {
            assertThat(context.getBean("cartPricer", CartPricer.class).totalPaise(Map.of("RUN-9", 1)))
                    .isEqualTo(3_999_00L);
            assertThat(context.getBean("wholesalePricer", CartPricer.class).totalPaise(Map.of("RUN-9", 1)))
                    .isEqualTo(3_200_00L);
        }
    }
    // endregion primary

    // region lite
    @Configuration   // proxyBeanMethods defaults to true
    static class FullConfig {
        final AtomicInteger priceListsMade = new AtomicInteger();

        @Bean
        CartPricer.PriceList priceList() {
            priceListsMade.incrementAndGet();
            return sku -> 100_00L;
        }

        @Bean
        CartPricer cartPricer() {
            return new CartPricer(priceList(), subtotal -> 0);   // calls the @Bean method directly
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class LiteConfig {
        final AtomicInteger priceListsMade = new AtomicInteger();

        @Bean
        CartPricer.PriceList priceList() {
            priceListsMade.incrementAndGet();
            return sku -> 100_00L;
        }

        @Bean
        CartPricer cartPricer() {
            return new CartPricer(priceList(), subtotal -> 0);   // the same call, without the proxy
        }
    }

    @Test
    void withoutProxyBeanMethodsADirectCallMakesASecondCopy() {
        try (var full = new AnnotationConfigApplicationContext(FullConfig.class);
             var lite = new AnnotationConfigApplicationContext(LiteConfig.class)) {

            assertThat(full.getBean(FullConfig.class).priceListsMade).hasValue(1);   // the proxy returned the bean
            assertThat(lite.getBean(LiteConfig.class).priceListsMade).hasValue(2);   // a plain Java call ran it again
        }
    }
    // endregion lite
}
