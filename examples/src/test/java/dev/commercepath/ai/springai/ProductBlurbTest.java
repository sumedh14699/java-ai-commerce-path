package dev.commercepath.ai.springai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class ProductBlurbTest {

    static final String TEXT = "Light mesh keeps your feet cool. The rubber sole grips wet roads.";

    // region stream-test
    @Test
    void sendsTheDescriptionPieceByPiece() {
        ScriptedChatModel model = new ScriptedChatModel().answers(TEXT);
        ProductBlurb blurb = new ProductBlurb(ChatClient.create(model), Duration.ofSeconds(5));

        List<String> pieces = blurb.write("Pace Runner", "mesh upper; rubber sole").collectList().block();

        assertThat(pieces).hasSize(12).startsWith("Light ", "mesh ");
        assertThat(String.join("", pieces)).isEqualTo(TEXT);
        assertThat(model.lastUserText()).contains("Product: Pace Runner", "Facts: mesh upper; rubber sole");
    }

    @Test
    void aStreamThatBreaksKeepsWhatWasSentAndSaysItStopped() {
        ScriptedChatModel model = new ScriptedChatModel().breaksAfter(TEXT, 3);
        ProductBlurb blurb = new ProductBlurb(ChatClient.create(model), Duration.ofSeconds(5));

        List<String> pieces = blurb.write("Pace Runner", "mesh upper; rubber sole").collectList().block();

        assertThat(String.join("", pieces)).isEqualTo("Light mesh keeps " + ProductBlurb.STOPPED);
    }

    @Test
    void aStreamThatGoesQuietIsCutOffAfterTheLongestGap() {
        ScriptedChatModel model = new ScriptedChatModel().goesQuiet();
        ProductBlurb blurb = new ProductBlurb(ChatClient.create(model), Duration.ofMillis(200));

        assertThat(blurb.write("Pace Runner", "mesh upper").collectList().block(Duration.ofSeconds(5)))
                .containsExactly(ProductBlurb.STOPPED);
    }
    // endregion stream-test
}
