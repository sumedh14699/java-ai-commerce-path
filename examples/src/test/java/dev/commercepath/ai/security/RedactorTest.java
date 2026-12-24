package dev.commercepath.ai.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RedactorTest {

    // region mask-test
    @Test
    void cardNumbersPhoneNumbersAndEmailsAreMasked() {
        assertThat(Redactor.mask("Card 4111 1111 1111 1111 was charged twice. Call +91 98765 43210 "
                + "or mail asha.k+shop@example.com"))
                .isEqualTo("Card [card number] was charged twice. Call [phone number] or mail [email]");
    }

    @Test
    void aCardNumberIsMaskedWhenOtherDigitsTouchIt() {
        assertThat(Redactor.mask("4111 1111 1111 1111 12/27")).isEqualTo("[card number] 12/27");
        assertThat(Redactor.mask("4111 1111 1111 1111 123")).isEqualTo("[card number] 123");
        assertThat(Redactor.mask("size 9 4111 1111 1111 1111")).isEqualTo("size 9 [card number]");
    }

    @Test
    void theShopsOwnWordsAndNumbersSurvive() {
        String question = "Is the Trail Runner 2 (TR-2) in size 9 under ₹4,000? Order O-1001, by 2026-12-25.";
        assertThat(Redactor.mask(question)).isEqualTo(question);
    }

    @Test
    void aLongNumberThatFailsTheCheckDigitIsLeftAlone() {
        assertThat(Redactor.mask("Tracking 4111-1111-1111-1112")).isEqualTo("Tracking 4111-1111-1111-1112");
    }

    @Test
    void aNumberWrittenInWordsGetsThrough() {
        String words = "my number is nine eight seven six five, four three two one zero";
        // Patterns are a first layer, never the only one.
        assertThat(Redactor.mask(words)).isEqualTo(words);
    }
    // endregion mask-test

    @Test
    void phoneNumbersAreMaskedInTheUsualWaysOfWritingThem() {
        for (String phone : new String[] {"9876543210", "98765 43210", "98765-43210", "+919876543210",
                "+91-98765-43210", "09876543210"}) {
            assertThat(Redactor.mask("call " + phone + " today")).as(phone).isEqualTo("call [phone number] today");
        }
    }

    @Test
    void theLuhnCheckMatchesKnownTestNumbers() {
        assertThat(Redactor.passesLuhn("4111111111111111")).isTrue();
        assertThat(Redactor.passesLuhn("5555 5555 5555 4444")).isTrue();
        assertThat(Redactor.passesLuhn("4111111111111112")).isFalse();
    }
}
