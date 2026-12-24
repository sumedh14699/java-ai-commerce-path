package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@WebMvcTest(OrderController.class)
@Import({IdempotentOrders.class, InMemoryCatalogue.class, RestPitfallsTest.ShoeSizes.class})
class RestPitfallsTest {

    @Autowired
    MockMvcTester mvc;

    MvcTestResult post(String uri, String body) {
        return mvc.post().uri(uri).header("Idempotency-Key", OrderControllerTest.newKey())
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    // region unknown-field
    @Test
    void anUnknownFieldIsIgnored() {
        String typo = """
                {"customerId": "c-42", "lines": [{"sku": "RUN-9", "quantity": 1, "quantty": 2}]}
                """;   // the client meant to change the quantity to two

        assertThat(post("/orders", typo))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.lines[0].quantity").isEqualTo(1);
    }

    @Test
    void aMissingFieldIsReportedByValidation() {
        String typo = """
                {"customerId": "c-42", "lines": [{"sku": "RUN-9", "quantty": 2}]}
                """;

        assertThat(post("/orders", typo))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"errors": [{"field": "lines[0].quantity", "message": "must not be null"}]}
                        """);
    }
    // endregion unknown-field

    // region primitive
    /** The same rule with a primitive int: Jackson refuses to read a missing value before validation runs. */
    record ShoeSize(@Min(3) @Max(13) int uk) {}

    @RestController
    static class ShoeSizes {
        @PostMapping("/shoe-sizes")
        ShoeSize save(@Valid @RequestBody ShoeSize size) {
            return size;
        }
    }

    @Test
    void aMissingPrimitiveFailsBeforeValidationAndNamesNoField() {
        assertThat(post("/shoe-sizes", "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().doesNotHavePath("$.errors")
                .extractingPath("$.detail").isEqualTo("Failed to read request");
    }
    // endregion primitive

    // region optional-version
    /**
     * The same controller, with the version made optional and no default. Deliberately not annotated with
     * {@code @Configuration}: Spring's test support would treat a nested configuration class as this test
     * class's whole configuration, in place of the application's.
     */
    @EnableWebMvc
    static class OptionalVersion implements WebMvcConfigurer {
        @Override
        public void configureApiVersioning(ApiVersionConfigurer configurer) {
            configurer.useRequestHeader("API-Version").addSupportedVersions("1.0", "2.0").setVersionRequired(false);
        }

        @Bean
        ProductController productController() {
            return new ProductController(sku -> Optional.of(new Catalogue.Product(sku, "Trail running shoe", 3_999_00)));
        }
    }

    @Test
    void anOptionalVersionWithNoDefaultGivesOldClientsTheNewestFormat() {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.register(OptionalVersion.class);
            context.setServletContext(new MockServletContext());
            context.refresh();
            MockMvcTester optional = MockMvcTester.from(context);

            assertThat(optional.get().uri("/products/RUN-9"))   // a client written before 2.0 existed
                    .hasStatusOk()
                    .bodyJson().hasPath("$.price.amount").doesNotHavePath("$.pricePaise");
        }
    }
    // endregion optional-version
}
