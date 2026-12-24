package dev.commercepath.ai.security;

import java.util.List;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Customer reviews as a tool. Customers write them, so their text is untrusted: anyone who can post a review can
 * put words in front of the model.
 */
public final class ReviewTools {

    // region records
    /** A review as the shop stores it: what the customer wrote, unchanged. */
    public record Review(int stars, String text) {
    }

    /** What the model gets: where the text came from, and the text without invisible characters. */
    public record ReviewForModel(String source, int stars, String text, boolean invisibleTextRemoved) {
    }
    // endregion records

    private final Map<String, List<Review>> bySku;

    public ReviewTools(Map<String, List<Review>> bySku) {
        this.bySku = Map.copyOf(bySku);
    }

    // region tool
    @Tool(description = "Read what customers wrote about one product. Each review has a star rating from 1 to 5 "
            + "and the customer's own words.")
    public List<ReviewForModel> readReviews(
            @ToolParam(description = "Product code from searchProducts, such as 'TR-2'") String sku) {
        return bySku.getOrDefault(sku, List.of()).stream()
                .map(review -> {
                    String clean = InvisibleText.strip(review.text());
                    return new ReviewForModel("customer review", review.stars(), clean,
                            !clean.equals(review.text()));
                })
                .toList();
        // Spring AI turns the list into JSON, so a review cannot close a quote and pass for the shop's own text.
    }
    // endregion tool
}
