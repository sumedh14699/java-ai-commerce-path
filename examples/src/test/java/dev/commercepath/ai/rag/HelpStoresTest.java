package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgDistanceType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Store behaviour that needs no database. The PostgreSQL tests are in {@link HelpStoresPostgresTest}. */
class HelpStoresTest {

    static List<String> refs(VectorStore store, String question, int topK) {
        return store.similaritySearch(SearchRequest.builder().query(question).topK(topK).build()).stream()
                .map(HelpAnswerer::ref).toList();
    }

    // region ids-test
    @Test
    void stableIdsReplaceTheChunksWhenThePagesAreAddedAgain() {
        VectorStore store = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);
        store.add(HelpChunker.bySection(ShopHelpPages.RETURNS));
        store.add(HelpChunker.bySection(ShopHelpPages.RETURNS)); // the nightly re-index

        assertThat(refs(store, "How do I return my order?", 4)).doesNotHaveDuplicates();
    }

    @Test
    void randomIdsAddEveryChunkAgain() {
        VectorStore store = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);
        for (int night = 1; night <= 2; night++) {
            store.add(HelpChunker.bySection(ShopHelpPages.RETURNS).stream()
                    .map(chunk -> new Document(chunk.getText(), chunk.getMetadata())) // a new random id each time
                    .toList());
        }

        List<String> top = refs(store, "How do I return my order?", 2);
        assertThat(top.get(0)).isEqualTo(top.get(1)); // the same section twice, crowding out the next best
    }
    // endregion ids-test

    // region search-sql
    /** Records the search SQL instead of running it. */
    static final class RecordingJdbcTemplate extends JdbcTemplate {

        final List<String> statements = new ArrayList<>();

        @Override
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
            statements.add(sql);
            return List.of();
        }
    }

    @Test
    void theSearchFiltersOnDistanceInsideTheQuery() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        PgVectorStore store = PgVectorStore.builder(jdbc, LocalEmbeddingModel.INSTANCE)
                .dimensions(LocalEmbeddingModel.DIMENSIONS)
                .distanceType(PgDistanceType.COSINE_DISTANCE)
                .build();

        store.similaritySearch(SearchRequest.builder()
                .query("Where is my parcel?")
                .topK(4)
                .similarityThreshold(0.30)
                .filterExpression(new FilterExpressionBuilder().eq("audience", "public").build())
                .build());

        String sql = jdbc.statements.getFirst();
        System.out.println("SEARCH SQL " + sql);
        assertThat(sql).contains("embedding <=> ? < ?").contains("ORDER BY distance LIMIT ?");
    }
    // endregion search-sql
}
