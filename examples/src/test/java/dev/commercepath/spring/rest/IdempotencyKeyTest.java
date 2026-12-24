package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdempotencyKeyTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "\"8e03978e-40d5-43e8-bc93-6894a57f9324\"",   // the draft's form: a quoted string
            "8e03978e-40d5-43e8-bc93-6894a57f9324",       // the bare value is accepted too
            " \"8e03978e-40d5-43e8-bc93-6894a57f9324\" ",
    })
    void acceptsAUuidWithOrWithoutQuotes(String header) {
        assertThat(IdempotencyKey.parse(header)).isEqualTo("8e03978e-40d5-43e8-bc93-6894a57f9324");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"\"", "1", "order-1", "\"8e03978e-40d5-43e8-bc93\"",
            "8e03978e-40d5-43e8-bc93-6894a57f9324' OR '1'='1"})
    void rejectsAnythingThatIsNotAUuid(String header) {
        assertThatThrownBy(() -> IdempotencyKey.parse(header)).isInstanceOf(IdempotencyKey.InvalidException.class);
    }
}
