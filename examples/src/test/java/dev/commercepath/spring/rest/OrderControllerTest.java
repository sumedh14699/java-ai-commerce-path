package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

// region setup
/** Starts only the web layer: this controller, the error handling and the MVC config, with no server. */
@WebMvcTest(OrderController.class)
@Import({IdempotentOrders.class, InMemoryCatalogue.class})
class OrderControllerTest {

    static final String ORDER = """
            {"customerId": "c-42",
             "lines": [{"sku": "RUN-9", "quantity": 1}, {"sku": "SOX-1", "quantity": 2}]}
            """;

    @Autowired
    MockMvcTester mvc;

    MvcTestResult post(String idempotencyKey, String body) {
        return mvc.post().uri("/orders")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    static String newKey() {
        return "\"" + UUID.randomUUID() + "\"";   // the context is shared between tests, so each uses its own key
    }
    // endregion setup

    // region created
    @Test
    void placingAnOrderReturns201AndWhereToFindIt() {
        MvcTestResult created = post(newKey(), ORDER);

        assertThat(created).hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"customerId": "c-42", "totalPaise": 439700}
                        """);

        String location = created.getResponse().getHeader("Location");
        assertThat(location).matches("http://localhost/orders/ord-\\d+");
        assertThat(mvc.get().uri(location)).hasStatusOk()
                .bodyJson().isLenientlyEqualTo("""
                        {"customerId": "c-42", "totalPaise": 439700}
                        """);
    }
    // endregion created

    // region retry
    @Test
    void aRetryWithTheSameKeyGetsTheSameAnswer() throws Exception {
        String key = newKey();

        MvcTestResult first = post(key, ORDER);
        MvcTestResult retry = post(key, ORDER);

        assertThat(retry).hasStatus(HttpStatus.CREATED);
        assertThat(retry.getResponse().getHeader("Location")).isEqualTo(first.getResponse().getHeader("Location"));
        assertThat(retry.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
    }

    @Test
    void theSameKeyWithADifferentOrderIs422() {
        String key = newKey();
        post(key, ORDER);

        assertThat(post(key, ORDER.replace("\"quantity\": 2", "\"quantity\": 3")))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .bodyJson().isLenientlyEqualTo("""
                        {"type": "https://example.com/problems/idempotency-key-reused",
                         "title": "Idempotency-Key is already used",
                         "status": 422}
                        """);
    }
    // endregion retry

    @Test
    void aNewKeyIsANewOrder() {
        String first = post(newKey(), ORDER).getResponse().getHeader("Location");
        String second = post(newKey(), ORDER).getResponse().getHeader("Location");

        assertThat(second).isNotEqualTo(first);
    }
}
