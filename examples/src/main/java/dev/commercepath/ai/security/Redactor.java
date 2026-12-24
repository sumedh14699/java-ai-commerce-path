package dev.commercepath.ai.security;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks card numbers, phone numbers and email addresses in what a customer types, before the text goes to the model
 * provider and into logs. Patterns catch the usual ways of writing them and nothing else, so this is a first layer,
 * not a guarantee.
 */
public final class Redactor {

    private Redactor() {
    }

    // region mask
    private static final Pattern DIGIT_GROUPS = Pattern.compile("(?<!\\d)\\d+(?:[ -]\\d+)*(?!\\d)");
    private static final Pattern GROUP = Pattern.compile("\\d+");
    private static final Pattern PHONE = Pattern.compile("(?<![\\d+])(?:\\+91[ -]?|0)?\\d{5}[ -]?\\d{5}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");

    public static String mask(String text) {
        // Cards first: a card number holds runs of ten digits that would pass for a phone number.
        String out = DIGIT_GROUPS.matcher(text).replaceAll(m -> Matcher.quoteReplacement(maskCard(m.group())));
        out = PHONE.matcher(out).replaceAll("[phone number]");
        return EMAIL.matcher(out).replaceAll("[email]");
    }

    /**
     * Masks a card number inside digit groups such as "9 4111 1111 1111 1111 12". Matching the whole run would
     * take in the size or the expiry date, fail the check digit, and let the card through.
     */
    static String maskCard(String groups) {
        List<MatchResult> parts = GROUP.matcher(groups).results().toList();
        for (int first = 0; first < parts.size(); first++) {
            for (int last = parts.size() - 1; last >= first; last--) {
                String span = groups.substring(parts.get(first).start(), parts.get(last).end());
                int digits = span.replaceAll("[ -]", "").length();
                if (digits >= 13 && digits <= 19 && passesLuhn(span)) {
                    return groups.substring(0, parts.get(first).start()) + "[card number]"
                            + maskCard(groups.substring(parts.get(last).end()));
                }
            }
        }
        return groups;
    }

    /** The check digit card numbers carry. About one in ten random digit strings passes it too. */
    static boolean passesLuhn(String number) {
        String digits = number.replaceAll("[ -]", "");
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(digits.length() - 1 - i) - '0';
            if (i % 2 == 1) {
                digit = digit * 2 > 9 ? digit * 2 - 9 : digit * 2;
            }
            sum += digit;
        }
        return sum % 10 == 0;
    }
    // endregion mask
}
