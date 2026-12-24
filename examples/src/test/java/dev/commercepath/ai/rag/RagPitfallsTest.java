package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.springai.ScriptedChatModel;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.task.SyncTaskExecutor;

/** Each test shows a mistake that runs without an error and still gives a customer the wrong thing. */
class RagPitfallsTest {

    static final VectorStore STORE = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);

    static {
        STORE.add(ShopHelpPages.sectionChunks()); // public and staff pages, as one index usually holds both
    }

    // region default-threshold
    @Test
    void theDefaultSearchReturnsFourChunksForAnyQuestionAtAll() {
        SearchRequest request = SearchRequest.builder().query("Do you sell kitchen knives?").build();

        List<Document> found = STORE.similaritySearch(request);

        assertThat(request.getTopK()).isEqualTo(4);
        assertThat(request.getSimilarityThreshold()).isZero();
        assertThat(found).hasSize(4)
                .allSatisfy(chunk -> assertThat(chunk.getScore()).isLessThan(HelpAnswerer.MIN_SIMILARITY));
    }
    // endregion default-threshold

    // region no-filter
    @Test
    void withoutAnAudienceFilterAStaffNoteIsTheBestMatch() {
        Document best = STORE.similaritySearch(SearchRequest.builder()
                .query("Can staff approve a refund on worn shoes?").topK(1).build()).getFirst();

        assertThat(best.getMetadata()).containsEntry("audience", "staff");
        assertThat(best.getText()).contains("up to ₹2,000 without a manager");
    }
    // endregion no-filter

    // region filter-injection
    @Test
    void aFilterJoinedFromTextLetsTheCallerRewriteIt() {
        String page = "returns' || audience == 'staff";  // from a request parameter such as ?page=...
        var b = new FilterExpressionBuilder();

        List<Document> joined = STORE.similaritySearch(SearchRequest.builder().query("refund on worn shoes").topK(8)
                .filterExpression("audience == 'public' && page == '" + page + "'").build());
        List<Document> built = STORE.similaritySearch(SearchRequest.builder().query("refund on worn shoes").topK(8)
                .filterExpression(b.and(b.eq("audience", "public"), b.eq("page", page)).build()).build());

        assertThat(joined).anyMatch(chunk -> "staff".equals(chunk.getMetadata().get("audience")));
        assertThat(built).isEmpty(); // no page has that odd name, so nothing matches
    }
    // endregion filter-injection

    // region line-breaks
    @Test
    void aRenderedTemplateUsesTheLineBreaksOfTheMachineItRunsOn() {
        ScriptedChatModel model = new ScriptedChatModel().answers("ok");

        ChatClient.create(model).prompt()
                .user(u -> u.text("Extracts:\n{extracts}").param("extracts", "line one\nline two"))
                .call().content();

        String br = System.lineSeparator(); // "\r\n" on Windows, "\n" on Linux
        assertThat(model.lastUserText()).isEqualTo("Extracts:" + br + "line one" + br + "line two");
    }
    // endregion line-breaks

    // region advisor
    static RetrievalAugmentationAdvisor.Builder builtInAdvisor() {
        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(VectorStoreDocumentRetriever.builder()
                        .vectorStore(STORE)
                        .similarityThreshold(HelpAnswerer.MIN_SIMILARITY)
                        .topK(4)
                        .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                        .build())
                .taskExecutor(new SyncTaskExecutor());
    }

    @Test
    void theBuiltInAdvisorStillCallsTheModelWhenNothingMatches() {
        ScriptedChatModel model = new ScriptedChatModel().answers("Sorry, I can only help with our shop.");

        ChatClient.create(model).prompt().advisors(builtInAdvisor().build())
                .user("Do you sell kitchen knives?").call().content();

        assertThat(model.prompts).hasSize(1); // a paid call for a question with no context
        assertThat(model.lastUserText())
                .startsWith("The user query is outside your knowledge base.")
                .doesNotContain("kitchen knives"); // the question itself is replaced
    }

    @Test
    void allowingEmptyContextSendsTheBareQuestion() {
        ScriptedChatModel model = new ScriptedChatModel().answers("Yes, we sell a fine chef's knife.");

        ChatClient.create(model).prompt()
                .advisors(builtInAdvisor()
                        .queryAugmenter(ContextualQueryAugmenter.builder().allowEmptyContext(true).build())
                        .build())
                .user("Do you sell kitchen knives?").call().content();

        assertThat(model.lastUserText()).isEqualTo("Do you sell kitchen knives?"); // nothing to stop an invented answer
    }

    @Test
    void theBuiltInPromptGivesTheExtractsNoReferencesToCite() {
        ScriptedChatModel model = new ScriptedChatModel().answers("Only if they are faulty.");

        ChatClient.create(model).prompt().advisors(builtInAdvisor().build())
                .user("Can I send back trainers I wore once?").call().content();

        System.out.println("BUILT-IN PROMPT\n" + model.lastUserText());
        assertThat(model.lastUserText())
                .contains("worn outdoors")
                .contains("Avoid statements like \"Based on the context...\"")
                .doesNotContain("returns-2"); // the extracts carry no reference the answer could cite
    }
    // endregion advisor
}
