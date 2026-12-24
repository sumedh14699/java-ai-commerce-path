package dev.commercepath.spring.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ShopControllerTest {

    TestShop shop;

    @BeforeEach
    void start() {
        shop = TestShop.start(SecurityConfig.class, ShopController.class, AccessDeniedAdvice.class);
    }

    @AfterEach
    void stop() {
        shop.close();
    }

    // region ownership-test
    @Test
    void aCustomerCannotReadAnotherCustomersOrder() {
        String c42 = TestTokens.customer();

        assertThat(shop.get("/orders/ord-1", c42)).hasStatusOk();
        assertThat(shop.get("/orders/ord-2", c42)).hasStatus(HttpStatus.NOT_FOUND);     // c-77's order
        assertThat(shop.get("/orders/ord-404", c42)).hasStatus(HttpStatus.NOT_FOUND);   // no such order
    }

    @Test
    void theOwnerOfTheOtherOrderCanReadIt() {
        String c77 = TestTokens.customer(claims -> claims.subject("c-77"));

        assertThat(shop.get("/orders/ord-2", c77)).hasStatusOk();
    }
    // endregion ownership-test

    // region refund-test
    @Test
    void aCustomerCannotRefundEvenTheirOwnOrder() {
        assertThat(shop.post("/orders/ord-1/refund", TestTokens.customer())).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void staffCanRefund() {
        assertThat(shop.post("/orders/ord-1/refund", TestTokens.staff())).hasStatusOk()
                .bodyJson().isLenientlyEqualTo("""
                        {"id": "ord-1", "status": "REFUNDED"}
                        """);
    }
    // endregion refund-test
}
