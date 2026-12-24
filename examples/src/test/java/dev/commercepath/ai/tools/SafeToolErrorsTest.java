package dev.commercepath.ai.tools;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

class SafeToolErrorsTest {

    static final ToolDefinition CHECK_STOCK = ToolDefinition.builder()
            .name("checkStock").description("Check stock").inputSchema("{}").build();

    final SafeToolErrors errors = new SafeToolErrors();

    @Test
    void aShopRefusalIsPassedOnBecauseItWasWrittenForCustomers() {
        String result = errors.process(new ToolExecutionException(CHECK_STOCK, new ShopException("No product has the code XX-9")));

        assertThat(result).isEqualTo("Error: No product has the code XX-9");
    }

    @Test
    void anyOtherFailureGivesTheModelAFixedMessage() {
        String result = errors.process(new ToolExecutionException(CHECK_STOCK,
                new IllegalStateException("Connection to stock-db.internal:5432 refused for user shop_rw")));

        assertThat(result)
                .isEqualTo("Error: the checkStock tool failed. Do not call it again. Tell the customer that something "
                        + "went wrong and that they can try again later.")
                .doesNotContain("stock-db");
    }
}
