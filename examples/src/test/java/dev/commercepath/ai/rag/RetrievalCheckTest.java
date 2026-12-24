package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.commercepath.ai.rag.RetrievalCheck.Labelled;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

class RetrievalCheckTest {

    private static final List<Labelled> TWO = List.of(new Labelled("a?", "apple"), new Labelled("b?", "banana"));

    @Test
    void hitsCountsTheQuestionsWhosePhraseIsInTheFirstKResults() {
        Map<String, List<String>> results = Map.of(
                "a?", List.of("an apple a day", "pears"),
                "b?", List.of("pears", "plums", "a banana"));

        assertThat(RetrievalCheck.hits(TWO, 1, results::get)).isEqualTo(1);
        assertThat(RetrievalCheck.hits(TWO, 3, results::get)).isEqualTo(2);
        assertThat(RetrievalCheck.misses(TWO, 1, results::get)).extracting(Labelled::question).containsExactly("b?");
    }

    @Test
    void meanReciprocalRankRewardsAHigherPlaceAndCountsAMissAsZero() {
        Map<String, List<String>> results = Map.of(
                "a?", List.of("pears", "an apple"),   // rank 2: 1/2
                "b?", List.of("pears", "plums"));     // missing: 0

        assertThat(RetrievalCheck.meanReciprocalRank(TWO, results::get)).isEqualTo(0.25, within(1e-9));
    }

    // region compare-chunking
    record Measured(int hitsAt1, int hitsAt4, double mrr, int meanCharacters, List<String> missedAt4) {
    }

    /** Public chunks only, top 4, as the answerer searches. */
    static Function<String, List<String>> search(List<Document> chunks) {
        VectorStore store = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);
        store.add(chunks);
        return question -> store.similaritySearch(SearchRequest.builder()
                        .query(question)
                        .topK(4)
                        .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                        .build())
                .stream().map(Document::getText).toList();
    }

    static Measured measure(List<Document> chunks) {
        Function<String, List<String>> search = search(chunks);
        int meanCharacters = (int) chunks.stream().mapToInt(c -> c.getText().length()).average().orElse(0);
        List<String> missed = RetrievalCheck.misses(ShopHelpPages.QUESTIONS, 4, search).stream()
                .map(Labelled::question).toList();
        return new Measured(RetrievalCheck.hits(ShopHelpPages.QUESTIONS, 1, search),
                RetrievalCheck.hits(ShopHelpPages.QUESTIONS, 4, search),
                RetrievalCheck.meanReciprocalRank(ShopHelpPages.QUESTIONS, search), meanCharacters, missed);
    }

    @Test
    void onTheseHelpPagesSmallChunksLoseAndWholePagesSendMoreText() {
        Measured sections = measure(ShopHelpPages.sectionChunks());
        Measured small = measure(ShopHelpPages.sizeChunks(30, 0));
        Measured pages = measure(ShopHelpPages.sizeChunks(800, 0)); // every page fits in one chunk
        System.out.println("RETRIEVAL of 13: sections " + sections + ", 30 tokens " + small + ", whole pages " + pages);

        assertThat(sections.hitsAt1()).isGreaterThanOrEqualTo(11);
        assertThat(sections.missedAt4()).containsExactly("The sole came off my shoes after two months");
        assertThat(small.hitsAt1()).isLessThan(sections.hitsAt1());
        assertThat(small.mrr()).isLessThan(sections.mrr());
        assertThat(pages.hitsAt4()).isEqualTo(13);                                   // finds the right page
        assertThat(pages.meanCharacters()).isGreaterThan(2 * sections.meanCharacters()); // and sends all of it
    }
    // endregion compare-chunking
}
