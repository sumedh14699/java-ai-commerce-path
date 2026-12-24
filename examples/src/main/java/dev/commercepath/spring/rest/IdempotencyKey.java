package dev.commercepath.spring.rest;

import java.util.regex.Pattern;

// region parse
/**
 * Reads the Idempotency-Key header. The IETF draft defines its value as a structured-field string, which is
 * written in quotes, and recommends a UUID. This API requires a UUID, with or without the quotes, and rejects
 * anything else, so a client cannot send a short, guessable key.
 */
public final class IdempotencyKey {

    private static final Pattern UUID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private IdempotencyKey() {}

    public static String parse(String header) {
        String value = header.strip();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        if (!UUID.matcher(value).matches()) {
            throw new InvalidException();
        }
        return value;
    }

    public static final class InvalidException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        InvalidException() {
            super("Idempotency-Key must be a UUID");
        }
    }
}
// endregion parse
