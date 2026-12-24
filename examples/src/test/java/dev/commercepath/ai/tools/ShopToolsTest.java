package dev.commercepath.ai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ShopToolsTest {

    static final Map<String, ToolCallback> TOOLS = Arrays.stream(ToolCallbacks.from(new ShopTools(Shop.withSampleCatalogue())))
            .collect(Collectors.toMap(t -> t.getToolDefinition().name(), t -> t));

    static JsonNode schema(String tool) {
        return JsonMapper.builder().build().readTree(TOOLS.get(tool).getToolDefinition().inputSchema());
    }

    static List<String> names(JsonNode node) {
        return node.isArray() ? node.valueStream().map(JsonNode::asString).toList() : List.copyOf(node.propertyNames());
    }

    // region schema-test
    @Test
    void theModelSeesFourToolsAndOnlyTheOrderNeedsApproval() {
        assertThat(TOOLS).containsOnlyKeys("searchProducts", "checkStock", "addToCart", "placeOrder");
        assertThat(TOOLS.get("placeOrder").getToolMetadata().requiresConfirmation()).isTrue();
        assertThat(TOOLS.get("addToCart").getToolMetadata().requiresConfirmation()).isFalse();
    }

    @Test
    void noToolAsksTheModelWhoTheCustomerIsOrWhatThePriceIs() {
        assertThat(names(schema("addToCart").path("properties"))).containsExactly("sku", "size", "quantity");
        assertThat(names(schema("addToCart").path("required"))).containsExactly("sku", "size", "quantity");
        assertThat(names(schema("searchProducts").path("required"))).containsExactly("query"); // price, size optional
        assertThat(names(schema("placeOrder").path("properties"))).isEmpty();  // nothing for the model to fill in
    }
    // endregion schema-test

    @Test
    void placeOrderRefusesToRunWithoutAnApprovedTotal() {
        ShopTools tools = new ShopTools(Shop.withSampleCatalogue());

        assertThatThrownBy(() -> tools.placeOrder(new ToolContext(Map.of(ShopTools.CUSTOMER_ID, "c-1"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("placeOrder ran without an approved total");
    }
}
