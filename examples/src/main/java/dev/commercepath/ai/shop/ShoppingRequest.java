package dev.commercepath.ai.shop;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * What a customer asked for, as search filters. A model fills this in from free text such as
 * "running shoes under ₹4,000, size 9, by Friday"; the service then checks it before using it.
 */
// region request
public record ShoppingRequest(
        String category,        // "running shoes"
        Integer maxPriceRupees, // 4000, or null when the customer gave no budget
        String size,            // "9", or null
        LocalDate neededBy) {   // the latest delivery date, or null

    /** What is wrong with the filters, if anything. Model output is input, so it is checked like input. */
    public List<String> problems(LocalDate today) {
        List<String> problems = new ArrayList<>();
        if (category == null || category.isBlank()) {
            problems.add("no product category");
        }
        if (maxPriceRupees != null && maxPriceRupees <= 0) {
            problems.add("a budget must be more than zero");
        }
        if (neededBy != null && neededBy.isBefore(today)) {
            problems.add("the delivery date " + neededBy + " has passed");
        }
        if (neededBy != null && neededBy.isAfter(today.plusDays(90))) {
            problems.add("the delivery date " + neededBy + " is more than 90 days away");
        }
        return problems;
    }
}
// endregion request
