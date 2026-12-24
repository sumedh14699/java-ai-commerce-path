package dev.commercepath.ai.shop;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import org.junit.jupiter.api.Test;

class ReadingTest {

    /** No default branch: if a third kind of Reading is added, this stops compiling until it is handled. */
    static String replyTo(Reading reading) {
        return switch (reading) {
            case Understood(ShoppingRequest request) -> "Searching for " + request.category();
            case NotUnderstood(String reason) -> "Sorry, I could not use that: " + reason + ". Could you rephrase?";
        };
    }

    @Test
    void everyReadingGetsAReplyForTheCustomer() {
        assertThat(replyTo(new Understood(new ShoppingRequest("running shoes", 4000, "9", null))))
                .isEqualTo("Searching for running shoes");
        assertThat(replyTo(new NotUnderstood("no product category")))
                .isEqualTo("Sorry, I could not use that: no product category. Could you rephrase?");
    }
}
