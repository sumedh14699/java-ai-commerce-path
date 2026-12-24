package dev.commercepath.spring.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.spring.rest.ApiErrors;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** ApiErrors is the REST lesson's error handler. Its last handler catches every Exception. */
class AccessDeniedAdviceTest {

    // region catch-all
    @Test
    void withOnlyACatchAllHandlerARefusedCallBecomesA500() {
        try (TestShop shop = TestShop.start(SecurityConfig.class, ShopController.class, ApiErrors.class)) {
            MvcTestResult result = shop.post("/orders/ord-1/refund", TestTokens.customer());

            assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Test
    void theAdviceHandsTheRefusalBackSoItIsA403() {
        try (TestShop shop = TestShop.start(
                SecurityConfig.class, ShopController.class, ApiErrors.class, AccessDeniedAdvice.class)) {
            MvcTestResult result = shop.post("/orders/ord-1/refund", TestTokens.customer());

            assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(result.getResponse().getHeader("WWW-Authenticate")).contains("error=\"insufficient_scope\"");
        }
    }
    // endregion catch-all

    @Test
    void otherErrorsStillGetTheRestLessonsProblemDetails() {
        try (TestShop shop = TestShop.start(
                SecurityConfig.class, ShopController.class, ApiErrors.class, AccessDeniedAdvice.class)) {
            MvcTestResult result = shop.get("/orders/ord-1/no-such-page", TestTokens.customer());

            assertThat(result).hasStatus(HttpStatus.NOT_FOUND).hasContentType("application/problem+json");
        }
    }
}
