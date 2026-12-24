package dev.commercepath.ai.springai;

import java.time.Duration;
import org.springframework.ai.chat.client.ChatClient;
import reactor.core.publisher.Flux;

/** Writes a short product description and streams it to the page as it is written. */
public final class ProductBlurb {

    static final String STOPPED = " [The description stopped early. Please refresh to try again.]";

    private final ChatClient chat;
    private final Duration maxGap;

    public ProductBlurb(ChatClient chat, Duration maxGap) {
        this.chat = chat;
        this.maxGap = maxGap;
    }

    // region stream
    public Flux<String> write(String productName, String facts) {
        return chat.prompt()
                .system("Write two plain sentences for a product page. Use only the facts given. "
                        + "Do not mention prices or stock.")
                .user(u -> u.text("Product: {name}\nFacts: {facts}")
                        .param("name", productName)
                        .param("facts", facts))
                .stream()
                .content()
                .timeout(maxGap)                               // the longest wait for the next piece
                .onErrorResume(e -> Flux.just(STOPPED));      // the reader already has the first part
    }
    // endregion stream
}
