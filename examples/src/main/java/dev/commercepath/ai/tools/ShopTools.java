package dev.commercepath.ai.tools;

import java.util.List;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * The shop's services as tools the model may call. The model chooses the calls and their arguments; the shop does
 * the work and decides every price. Who the customer is comes from the tool context, which the model never sees.
 */
public final class ShopTools {

    public static final String CUSTOMER_ID = "customerId";
    public static final String APPROVED_TOTAL = "approvedTotalRupees";

    private final Shop shop;

    public ShopTools(Shop shop) {
        this.shop = shop;
    }

    // region read-tools
    @Tool(description = "Search the shop's shoes by words in their name or type. Returns each match with its "
            + "price in Indian rupees and the UK sizes in stock. Use it before you mention any product or price.")
    public List<Shop.ProductMatch> searchProducts(
            @ToolParam(description = "Words to search for, such as 'running shoes'") String query,
            @ToolParam(description = "Highest price in rupees, if the customer gave one", required = false)
            Long maxPriceRupees,
            @ToolParam(description = "UK size, such as '9', if the customer gave one", required = false)
            String size) {
        return shop.search(query, maxPriceRupees, size);
    }

    @Tool(description = "Check how many pairs of one product are in stock in one UK size.")
    public int checkStock(
            @ToolParam(description = "Product code from searchProducts, such as 'TR-2'") String sku,
            @ToolParam(description = "UK size, such as '9'") String size) {
        return shop.stock(sku, size);
    }
    // endregion read-tools

    // region write-tools
    @Tool(description = "Add pairs of one product in one UK size to the customer's cart. Returns the whole cart "
            + "with prices and the total worked out by the shop.")
    public Shop.Cart addToCart(
            @ToolParam(description = "Product code from searchProducts") String sku,
            @ToolParam(description = "UK size") String size,
            @ToolParam(description = "Number of pairs, 1 to 5") int quantity,
            ToolContext context) {
        return shop.addToCart(customerId(context), sku, size, quantity);
    }

    @Tool(description = "Place an order for everything in the customer's cart. Call it only when the customer asks "
            + "to order. The shop then asks the customer to approve the total before anything is ordered.",
            requiresConfirmation = true)
    public Shop.Order placeOrder(ToolContext context) {
        // The approved total travels in the tool context, outside the model, and only after approval.
        if (!(context.getContext().get(APPROVED_TOTAL) instanceof Long approvedTotal)) {
            throw new IllegalStateException("placeOrder ran without an approved total");
        }
        return shop.placeOrder(customerId(context), approvedTotal);
    }
    // endregion write-tools

    private static String customerId(ToolContext context) {
        return (String) context.getContext().get(CUSTOMER_ID);
    }
}
