package dev.commercepath.ai.rag;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

/** Turns the shop's help pages into chunks: the pieces that are embedded, stored and retrieved. */
public final class HelpChunker {

    // region page
    /** One help page in Markdown, with "## " section headings. Staff pages must never reach a customer. */
    public record Page(String id, String title, Audience audience, String markdown) {
    }

    public enum Audience { PUBLIC, STAFF }
    // endregion page

    // region by-section
    /**
     * One chunk per section. Each chunk starts with its page title and heading, so it still makes sense when it is
     * read alone, as it will be in a prompt.
     */
    public static List<Document> bySection(Page page) {
        List<Document> chunks = new ArrayList<>();
        int number = 0;
        for (String section : page.markdown().split("(?m)^## ")) {
            if (section.isBlank()) {
                continue;
            }
            int lineEnd = section.indexOf('\n');
            String heading = section.substring(0, lineEnd).strip();
            String body = section.substring(lineEnd + 1).strip();
            number++;
            chunks.add(chunk(page, page.id() + "-" + number, page.title() + " > " + heading + "\n" + body));
        }
        return chunks;
    }
    // endregion by-section

    // region by-size
    /**
     * Fixed-size chunks over the whole page, as a general-purpose splitter makes them. The splitter counts tokens
     * with an OpenAI encoding (CL100K_BASE by default), not Claude's tokenizer, so sizes are approximate.
     */
    public static List<Document> bySize(Page page, int chunkTokens, int overlapTokens) {
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(chunkTokens)
                .withChunkOverlap(overlapTokens)
                .withMinChunkSizeChars(1)
                .withMinChunkLengthToEmbed(1)
                .build();
        List<Document> pieces = splitter.apply(List.of(new Document(page.markdown())));
        List<Document> chunks = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            chunks.add(chunk(page, page.id() + "-" + (i + 1), pieces.get(i).getText()));
        }
        return chunks;
    }
    // endregion by-size

    // region chunk
    static Document chunk(Page page, String ref, String text) {
        return Document.builder()
                // pgvector's table uses a UUID key by default, so derive one from the readable reference.
                .id(UUID.nameUUIDFromBytes(ref.getBytes(StandardCharsets.UTF_8)).toString())
                .text(text)
                .metadata(Map.of(
                        "ref", ref,                       // what the model cites, such as "returns-2"
                        "page", page.id(),
                        "audience", page.audience().name().toLowerCase(Locale.ROOT)))
                .build();
    }
    // endregion chunk

    private HelpChunker() {
    }
}
