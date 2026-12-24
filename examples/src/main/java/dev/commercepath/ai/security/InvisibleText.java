package dev.commercepath.ai.security;

/**
 * Characters a person does not see but a model reads. An attacker can hide a whole instruction in them, inside a
 * review that looks harmless on the page.
 */
public final class InvisibleText {

    private InvisibleText() {
    }

    // region invisible
    /** The characters OWASP's 2026 prompt injection entry says to strip, and one block it does not list. */
    static boolean invisible(int codePoint) {
        return (codePoint >= 0xE0000 && codePoint <= 0xE007F)     // tags: an invisible copy of any ASCII text
                || (codePoint >= 0xFE00 && codePoint <= 0xFE0F)   // variation selectors
                || (codePoint >= 0xE0100 && codePoint <= 0xE01EF) // variation selectors supplement (not in the list)
                || codePoint == 0x200B || codePoint == 0x200C      // zero width space and non-joiner
                || codePoint == 0x200D || codePoint == 0x2060;     // zero width joiner and word joiner
    }

    /**
     * The text without invisible characters. Use it on the copy of untrusted text that goes to the model, and keep
     * the stored text as it was: removing joiners changes how some Hindi and Malayalam words are drawn.
     */
    public static String strip(String text) {
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints().filter(cp -> !invisible(cp)).forEach(out::appendCodePoint);
        return out.toString();
    }

    /** The ASCII text hidden in tag characters, so a review that carries some can go to a person to check. */
    public static String hidden(String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints()
                .filter(cp -> cp >= 0xE0020 && cp <= 0xE007E)
                .forEach(cp -> out.append((char) (cp - 0xE0000)));
        return out.toString();
    }
    // endregion invisible
}
