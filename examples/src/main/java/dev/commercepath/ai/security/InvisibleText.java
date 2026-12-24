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
        // Tag characters: an invisible copy of any ASCII text.
        return (codePoint >= 0xE0000 && codePoint <= 0xE007F)
                // Variation selectors, and their supplement, which the list leaves out.
                || (codePoint >= 0xFE00 && codePoint <= 0xFE0F)
                || (codePoint >= 0xE0100 && codePoint <= 0xE01EF)
                // Zero width space, non-joiner and joiner, and word joiner.
                || codePoint == 0x200B || codePoint == 0x200C || codePoint == 0x200D || codePoint == 0x2060;
    }

    /** The text without invisible characters, for the copy of untrusted text that goes to the model. */
    public static String strip(String text) {
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints().filter(cp -> !invisible(cp)).forEach(out::appendCodePoint);
        return out.toString();
    }

    /**
     * The same, for text shown to people, except a joiner right after a letter of an Indian script. Unicode uses
     * those joiners to shape Hindi, Malayalam and other words, so removing them would change what people read.
     */
    public static String stripForDisplay(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int previous = -1;
        for (int cp : text.codePoints().toArray()) {
            boolean shapesAWord = (cp == 0x200C || cp == 0x200D) && previous >= 0x0900 && previous <= 0x0DFF;
            if (!invisible(cp) || shapesAWord) {
                out.appendCodePoint(cp);
            }
            previous = cp;
        }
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
