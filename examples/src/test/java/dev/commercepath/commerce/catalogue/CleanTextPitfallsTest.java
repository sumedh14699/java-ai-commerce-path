package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CleanTextPitfallsTest {

    // region looks-same
    @Test
    void textThatLooksTheSameCanBeTwoDifferentStrings() {
        // "é" as one character
        String typed = "Caf\u00E9 Runner";
        // "e" followed by a combining accent
        String pasted = "Cafe\u0301 Runner";

        assertThat(typed).isNotEqualTo(pasted);
        // two products with the same name
        assertThat(Set.of(typed, pasted)).hasSize(2);
        assertThat(Normalizer.normalize(pasted, Normalizer.Form.NFC)).isEqualTo(typed);
    }
    // endregion looks-same

    // region strip
    @Test
    void stripLeavesANoBreakSpace() {
        String fromSpreadsheet = "Trail Runner 2\u00A0";

        assertThat(fromSpreadsheet.strip()).isNotEqualTo("Trail Runner 2");
        assertThat(FeedCleaner.tidy(fromSpreadsheet)).isEqualTo("Trail Runner 2");
    }
    // endregion strip

    // region nfkc
    @Test
    void nfkcTurnsNineAndAHalfIntoNinetyOneSomething() {
        // NFKC spells "½" as 1, a fraction slash (U+2044) and 2, with no space before it
        String size = Normalizer.normalize("9\u00BD", Normalizer.Form.NFKC);

        assertThat(size).isEqualTo("91\u20442");
        // what a "keep the digits" clean-up leaves
        assertThat(size.replaceAll("[^0-9]", "")).isEqualTo("912");
    }
    // endregion nfkc

    // region barcode
    @Test
    void aBarcodeKeptAsANumberLosesItsLeadingZero() {
        String barcode = "0890123456789";

        assertThat(String.valueOf(Long.parseLong(barcode))).isEqualTo("890123456789");
    }
    // endregion barcode
}
