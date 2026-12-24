package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(OrderController.class)
@Import({IdempotentOrders.class, InMemoryCatalogue.class, ApiErrorsTest.TestEndpoints.class})
class ApiErrorsTest {

    /** Two endpoints that exist only in this test. */
    @RestController
    static class TestEndpoints {
        @GetMapping("/broken")
        String broken() {
            throw new IllegalStateException("connection to db-prod-7 refused for user shop_admin");
        }

        /** A constraint directly on a parameter turns on method validation for the whole method. */
        @PostMapping("/quotes")
        String quote(@RequestHeader("Coupon-Code") @Size(max = 12) String couponCode,
                     @Valid @RequestBody OrderRequest request) {
            return "ok";
        }
    }

    @Autowired
    MockMvcTester mvc;

    // region missing-key
    @Test
    void aMissingIdempotencyKeyIs400AndSaysWhatToDo() {
        assertThat(mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON).content(OrderControllerTest.ORDER))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().isStrictlyEqualTo("""
                        {"type": "https://example.com/problems/idempotency-key-missing",
                         "title": "Idempotency-Key is missing",
                         "status": 400,
                         "detail": "Send a new UUID in the Idempotency-Key header with each new order."}
                        """);
    }
    // endregion missing-key

    @Test
    void aKeyThatIsNotAUuidIs400() {
        assertThat(mvc.post().uri("/orders").header("Idempotency-Key", "1")
                .contentType(MediaType.APPLICATION_JSON).content(OrderControllerTest.ORDER))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.type").isEqualTo("https://example.com/problems/idempotency-key-invalid");
    }

    // region invalid
    @Test
    void anInvalidBodyListsEveryProblemAtOnce() {
        String invalid = """
                {"customerId": "", "lines": [{"sku": "run9", "quantity": 0}]}
                """;

        assertThat(mvc.post().uri("/orders").header("Idempotency-Key", OrderControllerTest.newKey())
                .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"type": "https://example.com/problems/invalid-request",
                         "title": "Invalid request",
                         "status": 400,
                         "errors": [
                           {"field": "customerId", "message": "must not be blank"},
                           {"field": "lines[0].quantity", "message": "must be greater than or equal to 1"},
                           {"field": "lines[0].sku", "message": "must look like RUN-9"}
                         ]}
                        """);
    }
    // endregion invalid

    // region method-validation
    @Test
    void aConstraintOnAParameterRaisesADifferentExceptionWithTheSameShape() {
        String invalid = """
                {"customerId": "c-42", "lines": [{"sku": "RUN-9", "quantity": 11}]}
                """;

        assertThat(mvc.post().uri("/quotes").header("Coupon-Code", "SUMMER-SALE-2027")
                .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"title": "Invalid request",
                         "errors": [
                           {"field": "couponCode", "message": "size must be between 0 and 12"},
                           {"field": "lines[0].quantity", "message": "must be less than or equal to 10"}
                         ]}
                        """);
    }
    // endregion method-validation

    @Test
    void anUnknownProductIs422AndAMissingOrderIs404() {
        String unknown = """
                {"customerId": "c-42", "lines": [{"sku": "RUN-99", "quantity": 1}]}
                """;
        assertThat(mvc.post().uri("/orders").header("Idempotency-Key", OrderControllerTest.newKey())
                .contentType(MediaType.APPLICATION_JSON).content(unknown))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .bodyJson().extractingPath("$.detail").isEqualTo("There is no product RUN-99");

        assertThat(mvc.get().uri("/orders/ord-404"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().doesNotHavePath("$.instance")      // Spring 7.1 no longer fills it with the path
                .extractingPath("$.title").isEqualTo("Order not found");
    }

    // region unexpected
    @Test
    void anUnexpectedErrorTellsTheClientNothingAboutTheSystem() {
        assertThat(mvc.get().uri("/broken"))
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyText().doesNotContain("db-prod-7").doesNotContain("shop_admin").doesNotContain("Exception");
        assertThat(mvc.get().uri("/broken"))
                .bodyJson().extractingPath("$.detail").isEqualTo("The error has been logged.");
    }
    // endregion unexpected
}
