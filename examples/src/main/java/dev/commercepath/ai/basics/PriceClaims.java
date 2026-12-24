package dev.commercepath.ai.basics;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A safety net for model text that mentions prices. The stronger fix is to keep prices out of model text
 * entirely and render them from the catalogue; this check catches a model that adds one anyway.
 */
public final class PriceClaims {

    // region claims
    // "₹3,999", "Rs. 3999", "INR 1,29,999.50": Indian grouping puts commas after every two digits above a
    // thousand, so commas are dropped rather than checked.
    private static final Pattern RUPEES =
            Pattern.compile("(?:₹|\\bRs\\.?|\\bINR)\\s?(\\d[\\d,]*(?:\\.\\d{1,2})?)");

    /** Every rupee amount in the text that is not one of the prices the service returned. */
    public static List<String> unsupported(String modelText, Set<BigDecimal> servicePrices) {
        Set<BigDecimal> known = servicePrices.stream()
                .map(BigDecimal::stripTrailingZeros)
                .collect(Collectors.toSet());
        List<String> unknown = new ArrayList<>();
        Matcher m = RUPEES.matcher(modelText);
        while (m.find()) {
            BigDecimal amount = new BigDecimal(m.group(1).replace(",", "")).stripTrailingZeros();
            if (!known.contains(amount)) {
                unknown.add(m.group());
            }
        }
        return unknown;
    }
    // endregion claims

    private PriceClaims() {
    }
}
