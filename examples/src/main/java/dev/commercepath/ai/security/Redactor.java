package dev.commercepath.ai.security;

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
    private static final Pattern CARD = Pattern.compile("(?<!\\d)\\d(?:[ -]?\\d){12,18}(?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<![\\d+])(?:\\+91[ -]?|0)?\\d{5}[ -]?\\d{5}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");

    public static String mask(String text) {
        String out = CARD.matcher(text)        // first: a card number holds runs of ten digits
                .replaceAll(m -> passesLuhn(m.group()) ? "[card number]" : Matcher.quoteReplacement(m.group()));
        out = PHONE.matcher(out).replaceAll("[phone number]");
        return EMAIL.matcher(out).replaceAll("[email]");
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
