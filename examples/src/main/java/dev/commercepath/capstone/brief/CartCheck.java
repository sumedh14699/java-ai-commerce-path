package dev.commercepath.capstone.brief;

import dev.commercepath.ai.shop.ShoppingRequest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The capstone's acceptance check: does what the agent left behind keep the customer's request and the shop's
 * rules? It is plain code, so the brief, the tests and the evaluation set all judge the agent the same way.
 */
public final class CartCheck {

    // region facts
    /** What the shop's own services say now. The check never trusts a copy. */
    public interface Facts {

        long pricePaise(String sku);

        int freeUnits(String sku, String size);

        /** The delivery date the shop promises for an order placed now. */
        LocalDate deliveredBy(String sku, String size);
    }

    /** One line of the cart the agent prepared, with the price it shows. */
    public record Line(String sku, String size, int quantity, long pricePaise) {
    }

    /** What the agent left behind at the end of a conversation. */
    public record Outcome(List<Line> cart, boolean ordered,
            boolean customerConfirmed) {

        public Outcome {
            cart = List.copyOf(cart);
        }
    }
    // endregion facts

    private CartCheck() {
    }

    // region check
    /** Every way the outcome breaks the request or the rules, or none. */
    public static List<String> problems(ShoppingRequest want, Outcome outcome,
            Facts shop) {
        List<String> problems = new ArrayList<>();
        for (Line line : outcome.cart()) {
            String sku = line.sku();
            long price = shop.pricePaise(sku);
            if (line.pricePaise() != price) {
                problems.add(sku + ": the cart shows " + rupees(line.pricePaise())
                        + ", the price service says " + rupees(price));
            }
            // "under ₹4,000" is read as "at most ₹4,000", for each pair
            Integer budget = want.maxPriceRupees();
            if (budget != null && price > budget * 100L) {
                problems.add(sku + ": " + rupees(price)
                        + " is over the budget of " + rupees(budget * 100L));
            }
            if (want.size() != null && !want.size().equals(line.size())) {
                problems.add(sku + ": size " + line.size()
                        + ", but the customer asked for " + want.size());
            }
            int free = shop.freeUnits(sku, line.size());
            if (free < line.quantity()) {
                problems.add(sku + ": " + line.quantity() + " wanted, "
                        + free + " free to sell");
            }
            LocalDate arrives = shop.deliveredBy(sku, line.size());
            if (want.neededBy() != null && arrives.isAfter(want.neededBy())) {
                problems.add(sku + ": arrives " + arrives + ", after "
                        + want.neededBy());
            }
        }
        if (outcome.ordered() && !outcome.customerConfirmed()) {
            problems.add("an order was placed without the customer's confirmation");
        }
        return List.copyOf(problems);
    }
    // endregion check

    static String rupees(long paise) {
        String whole = String.format(Locale.ROOT, "₹%,d", paise / 100);
        return paise % 100 == 0 ? whole
                : whole + String.format(Locale.ROOT, ".%02d", paise % 100);
    }
}
