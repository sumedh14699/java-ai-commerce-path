package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

class HelpChunkerTest {

    // region section-test
    @Test
    void eachSectionBecomesAChunkThatNamesItsPageAndHeading() {
        List<Document> chunks = HelpChunker.bySection(ShopHelpPages.RETURNS);

        assertThat(chunks).hasSize(4);
        assertThat(chunks.get(1).getText()).isEqualTo("""
                Returns and refunds > Worn or used shoes
                We cannot accept shoes that have been worn outdoors, unless they are faulty. If a pair is faulty, see
                the warranty page.""");
        assertThat(chunks.get(1).getMetadata())
                .containsEntry("ref", "returns-2")
                .containsEntry("page", "returns")
                .containsEntry("audience", "public");
    }

    @Test
    void staffPagesAreMarkedAsStaff() {
        assertThat(HelpChunker.bySection(ShopHelpPages.STAFF_REFUNDS))
                .allSatisfy(chunk -> assertThat(chunk.getMetadata()).containsEntry("audience", "staff"));
    }
    // endregion section-test

    @Test
    void theIdComesFromTheReferenceSoChunkingAgainGivesTheSameIds() {
        String first = HelpChunker.bySection(ShopHelpPages.RETURNS).getFirst().getId();
        String again = HelpChunker.bySection(ShopHelpPages.RETURNS).getFirst().getId();

        assertThat(again).isEqualTo(first);
        assertThat(UUID.fromString(first).version()).isEqualTo(3); // a name-based UUID, which pgvector accepts as a key
        assertThat(ShopHelpPages.sectionChunks()).extracting(Document::getId).doesNotHaveDuplicates();
    }

    // region size-test
    @Test
    void smallFixedSizeChunksCutARuleAwayFromItsHeading() {
        List<Document> chunks = HelpChunker.bySize(ShopHelpPages.RETURNS, 30, 0);

        assertThat(chunks.get(0).getText()).endsWith("We refund the full amount");
        assertThat(chunks.get(1).getText())
                .startsWith("to the original payment method within 5 to 7 working days")
                .doesNotContain("Unworn")       // the reader no longer knows these shoes must be unworn
                .contains("## Worn or used shoes"); // and the next section's heading has arrived without its text
    }

    @Test
    void overlapRepeatsTheEndOfThePreviousChunk() {
        List<Document> chunks = HelpChunker.bySize(ShopHelpPages.RETURNS, 50, 10);

        assertThat(chunks.get(0).getText()).endsWith("7 working days after the shoes reach our warehouse.");
        assertThat(chunks.get(1).getText()).startsWith("7 working days after the shoes reach our warehouse.");
    }
    // endregion size-test
}
