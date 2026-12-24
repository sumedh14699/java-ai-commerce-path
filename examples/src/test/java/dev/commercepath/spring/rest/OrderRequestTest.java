package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The constraints on their own, with Jakarta Bean Validation and no Spring. */
class OrderRequestTest {

    static ValidatorFactory factory;
    static Validator validator;

    @BeforeAll
    static void start() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void stop() {
        factory.close();
    }

    static Map<String, String> violations(OrderRequest request) {
        Map<String, String> byField = new TreeMap<>();
        for (ConstraintViolation<OrderRequest> violation : validator.validate(request)) {
            byField.put(violation.getPropertyPath().toString(), violation.getMessage());
        }
        return byField;
    }

    static OrderRequest.Line line(String sku, Integer quantity) {
        return new OrderRequest.Line(sku, quantity);
    }

    @Test
    void aGoodOrderHasNoViolations() {
        assertThat(violations(new OrderRequest("c-42", List.of(line("RUN-9", 1), line("SOX-1", 10))))).isEmpty();
    }

    @Test
    void eachFieldIsChecked() {
        assertThat(violations(new OrderRequest(" ", List.of(line("run9", 0), line("SOX-1", 11), line("SOX-1", null)))))
                .containsExactlyEntriesOf(new TreeMap<>(Map.of(
                        "customerId", "must not be blank",
                        "lines[0].quantity", "must be greater than or equal to 1",
                        "lines[0].sku", "must look like RUN-9",
                        "lines[1].quantity", "must be less than or equal to 10",
                        "lines[2].quantity", "must not be null")));
    }

    @Test
    void anOrderNeedsBetweenOneAndTwentyLinesAndNoNulls() {
        assertThat(violations(new OrderRequest("c-42", List.of())))
                .containsEntry("lines", "must not be empty");
        assertThat(violations(new OrderRequest("c-42", Collections.nCopies(21, line("SOX-1", 1)))))
                .containsEntry("lines", "size must be between 0 and 20");

        List<OrderRequest.Line> withNull = new ArrayList<>();
        withNull.add(null);
        assertThat(violations(new OrderRequest("c-42", withNull))).containsEntry("lines[0].<list element>", "must not be null");
    }
}
