package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

class SimilarityTest {

    @Test
    void sameDirectionIsOneOppositeIsMinusOneAndAtRightAnglesIsZero() {
        float[] east = {1, 0};

        assertThat(Similarity.cosine(east, new float[] {3, 0})).isEqualTo(1.0, within(1e-9)); // length is ignored
        assertThat(Similarity.cosine(east, new float[] {-2, 0})).isEqualTo(-1.0, within(1e-9));
        assertThat(Similarity.cosine(east, new float[] {0, 5})).isEqualTo(0.0, within(1e-9));
    }

    @Test
    void vectorsFromDifferentModelsCannotBeCompared() {
        assertThatThrownBy(() -> Similarity.cosine(new float[384], new float[1024]))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // region store-score
    @Test
    void theStoreScoreIsTheCosineOfTheQuestionAndTheChunk() {
        VectorStore store = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);
        store.add(HelpChunker.bySection(ShopHelpPages.GIFT_CARDS));
        String question = "Does a gift card expire?";

        Document best = store.similaritySearch(SearchRequest.builder().query(question).topK(1).build()).getFirst();

        float[] q = LocalEmbeddingModel.INSTANCE.embed(question);
        float[] chunk = LocalEmbeddingModel.INSTANCE.embed(best.getText());
        assertThat(best.getMetadata()).containsEntry("ref", "gift-cards-2");
        assertThat(best.getScore()).isEqualTo(Similarity.cosine(q, chunk), within(1e-5));
    }
    // endregion store-score

    @Test
    void theLocalModelGivesVectorsOf384Numbers() {
        assertThat(LocalEmbeddingModel.INSTANCE.embed("Where is my parcel?")).hasSize(LocalEmbeddingModel.DIMENSIONS);
        assertThat(LocalEmbeddingModel.INSTANCE.embed(List.of("one", "two"))).hasSize(2);
    }
}
