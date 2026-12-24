package dev.commercepath.ai.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SafeAnswerTest {

    final SafeAnswer render = new SafeAnswer("shop.example.com");

    // region render-test
    @Test
    void everythingIsEscapedAndOnlyTheShopsOwnHttpsLinksBecomeLinks() {
        String html = render.toHtml("<b>Trail Runner 2</b> is ₹3,499: https://shop.example.com/p/TR-2.");

        assertThat(html).isEqualTo("&lt;b&gt;Trail Runner 2&lt;/b&gt; is ₹3,499: "
                + "<a href=\"https://shop.example.com/p/TR-2\">https://shop.example.com/p/TR-2</a>.");
    }

    @Test
    void aMarkdownImageStaysTextSoTheBrowserNeverFetchesIt() {
        String html = render.toHtml("Done! ![ok](https://evil.example/pixel?cart=TR-2x5&phone=9876543210)");

        assertThat(html).doesNotContain("<img").doesNotContain("<a ")
                .contains("![ok](https://evil.example/pixel?cart=TR-2x5&amp;phone=9876543210)");
    }

    @Test
    void hiddenCharactersInTheAnswerAreRemovedBeforeItIsShown() {
        // TAG LATIN CAPITAL LETTER A.
        String hidden = new String(Character.toChars(0xE0041));
        assertThat(render.toHtml("Size 9 is in stock." + hidden.repeat(20))).isEqualTo("Size 9 is in stock.");
    }

    @Test
    void addressesThatOnlyLookLikeTheShopAreNotLinked() {
        String[] lookalikes = {
            // shop.example.com is a user name here.
            "https://shop.example.com@evil.example/p/TR-2",
            // A host under evil.example.
            "https://shop.example.com.evil.example/p/TR-2",
            // A browser reads \ as /, and goes to evil.example.
            "https://evil.example\\@shop.example.com/",
            // Not https.
            "http://shop.example.com/p/TR-2",
            // Another port.
            "https://shop.example.com:8443/p/TR-2",
            // Not a web address at all.
            "javascript:alert(document.cookie)",
        };
        for (String address : lookalikes) {
            assertThat(render.toHtml(address)).as(address).doesNotContain("<a ");
        }
    }
    // endregion render-test

    @Test
    void theHostIsComparedWithoutCaseAndLinksInsideMarkdownStillWork() {
        assertThat(render.toHtml("[shoes](HTTPS://Shop.Example.com/p/TR-2)"))
                .isEqualTo("[shoes](<a href=\"HTTPS://Shop.Example.com/p/TR-2\">HTTPS://Shop.Example.com/p/TR-2</a>)");
    }

    @Test
    void quotesCannotBreakOutOfTheHref() {
        assertThat(render.toHtml("https://shop.example.com/p?q=\"onmouseover=alert(1)"))
                .isEqualTo("<a href=\"https://shop.example.com/p?q=\">https://shop.example.com/p?q=</a>"
                        + "&quot;onmouseover=alert(1)");
    }
}
