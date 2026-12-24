package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(ProductController.class)
class ProductControllerTest {

    // region mock
    @Autowired
    MockMvcTester mvc;

    @MockitoBean   // replaces the Catalogue bean in this test's context with a Mockito mock
    Catalogue catalogue;

    @BeforeEach
    void stock() {
        given(catalogue.find("RUN-9"))
                .willReturn(Optional.of(new Catalogue.Product("RUN-9", "Trail running shoe", 3_999_00)));
    }
    // endregion mock

    // region shapes
    @Test
    void version1SendsThePriceInPaise() {
        assertThat(mvc.get().uri("/products/RUN-9").header("API-Version", "1.0"))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        {"sku": "RUN-9", "name": "Trail running shoe", "pricePaise": 399900}
                        """);
    }

    @Test
    void version2SendsAnAmountAndACurrency() {
        assertThat(mvc.get().uri("/products/RUN-9").header("API-Version", "2.0"))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        {"sku": "RUN-9", "name": "Trail running shoe",
                         "price": {"amount": "3999.00", "currency": "INR"}}
                        """);
    }
    // endregion shapes

    @Test
    void anUnknownProductIs404InEveryVersion() {
        for (String version : new String[] {"1.0", "2.0"}) {
            assertThat(mvc.get().uri("/products/NOPE-1").header("API-Version", version))
                    .hasStatus(HttpStatus.NOT_FOUND)
                    .bodyJson().extractingPath("$.detail").isEqualTo("There is no product NOPE-1");
        }
    }
}
