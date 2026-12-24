package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.rag.HelpAnswerer.Answer;
import dev.commercepath.ai.rag.HelpAnswerer.Answer.Answered;
import dev.commercepath.ai.rag.HelpAnswerer.Answer.NoAnswer;
import dev.commercepath.ai.springai.ScriptedChatModel;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/**
 * Retrieval here is real: the pages are embedded by a small local model. The chat model is scripted, so these
 * tests show what our code does with an answer, not how well Claude would write one.
 */
class HelpAnswererTest {

    static final VectorStore STORE = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);

    static {
        STORE.add(ShopHelpPages.sectionChunks());
    }

    final ScriptedChatModel model = new ScriptedChatModel();
    final HelpAnswerer answerer = new HelpAnswerer(STORE, ChatClient.create(model));

    // region threshold-test
    /** The best score a question gets from customer-visible chunks, with no threshold at all. */
    static double bestScore(String question) {
        return STORE.similaritySearch(SearchRequest.builder()
                        .query(question)
                        .topK(1)
                        .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                        .build())
                .getFirst().getScore();
    }

    @Test
    void theThresholdSitsBetweenOffTopicQuestionsAndRealOnes() {
        double weakestReal = ShopHelpPages.QUESTIONS.stream().mapToDouble(q -> bestScore(q.question())).min().orElseThrow();
        double strongestOffTopic = ShopHelpPages.OFF_TOPIC.stream().mapToDouble(HelpAnswererTest::bestScore).max().orElseThrow();
        System.out.printf("THRESHOLD weakest real %.3f, strongest off-topic %.3f%n", weakestReal, strongestOffTopic);

        // Margins on both sides, so a small change in the model's numbers does not flip a result.
        assertThat(strongestOffTopic).isLessThan(HelpAnswerer.MIN_SIMILARITY - 0.03);
        assertThat(weakestReal).isGreaterThan(HelpAnswerer.MIN_SIMILARITY + 0.03);
    }
    // endregion threshold-test

    // region answer-test
    @Test
    void anAnswerCitesTheExtractsItWasGiven() {
        model.answers("We refund the full amount within 5 to 7 working days after the shoes reach our warehouse "
                + "[returns-1].");

        Answer answer = answerer.answer("How long does a refund take?");

        assertThat(answer).isEqualTo(new Answered("We refund the full amount within 5 to 7 working days after the "
                + "shoes reach our warehouse [returns-1].", Set.of("returns-1")));
        assertThat(model.lastSystemText()).isEqualTo(HelpAnswerer.RULES);
        assertThat(model.lastUserText())
                .startsWith("Extracts:\n[returns-1] Returns and refunds > Unworn shoes\n")
                .endsWith("\n\nQuestion: How long does a refund take?");
    }

    @Test
    void aQuestionTheHelpPagesDoNotCoverNeverReachesTheModel() {
        for (String question : ShopHelpPages.OFF_TOPIC) {
            assertThat(answerer.answer(question))
                    .isEqualTo(new NoAnswer("no help page matches the question"));
        }
        assertThat(model.prompts).isEmpty();
    }
    // endregion answer-test

    // region stock-test
    @Test
    void aStockQuestionThatMentionsASizeStillPassesTheThreshold() {
        String question = "Is the Trail Runner 2 in stock in size 9?";

        List<Document> found = answerer.retrieve(question);
        assertThat(found).isNotEmpty();
        assertThat(HelpAnswerer.ref(found.getFirst())).startsWith("sizes-"); // the size guide, not stock

        model.answers("NO_ANSWER"); // what the rules ask for; whether Claude does it is for an evaluation set
        assertThat(answerer.answer(question)).isEqualTo(new NoAnswer("the help pages do not cover this"));
    }
    // endregion stock-test

    // region staff-test
    @Test
    void staffPagesNeverReachTheModelEvenWhenTheyMatchBest() {
        model.answers("NO_ANSWER");

        Answer answer = answerer.answer("Can staff approve a refund on worn shoes?");

        assertThat(answer).isEqualTo(new NoAnswer("the help pages do not cover this"));
        assertThat(model.lastUserText()).doesNotContain("staff-refunds").doesNotContain("goodwill");
    }
    // endregion staff-test

    // region checks-test
    @Test
    void aCitationOfAnExtractThatWasNotGivenIsRejected() {
        model.answers("Staff can approve up to ₹2,000 [staff-refunds-1].");

        assertThat(answerer.answer("Can I send back trainers I wore once?"))
                .isEqualTo(new NoAnswer("the answer cited extracts it was not given: [staff-refunds-1]"));
    }

    @Test
    void anAnswerWithNoCitationIsRejected() {
        model.answers("Yes, any time within a year.");

        assertThat(answerer.answer("Can I send back trainers I wore once?"))
                .isEqualTo(new NoAnswer("the answer cited no help page"));
    }

    @Test
    void anAnswerCutOffByTheTokenLimitIsRejected() {
        model.answers("Worn shoes can be returned only if", "max_tokens", 900, 400);

        assertThat(answerer.answer("Can I send back trainers I wore once?"))
                .isEqualTo(new NoAnswer("the model did not finish"));
    }

    @Test
    void bracesInAQuestionAreKeptAsText() {
        model.answers("NO_ANSWER");

        answerer.answer("My refund for order {extracts} is late. How long does a refund take?");

        assertThat(model.lastUserText())
                .endsWith("Question: My refund for order {extracts} is late. How long does a refund take?");
    }
    // endregion checks-test

    @Test
    void citationsAreTheReferencesInSquareBrackets() {
        assertThat(HelpAnswerer.citations("Yes [returns-1], within 30 days [sizes-3] [returns-1]."))
                .containsExactly("returns-1", "sizes-3");
        assertThat(HelpAnswerer.ref(Document.builder().text("x").metadata("ref", "payment-2").build()))
                .isEqualTo("payment-2");
    }
}
