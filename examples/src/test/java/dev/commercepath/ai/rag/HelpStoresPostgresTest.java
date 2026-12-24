package dev.commercepath.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.commercepath.ai.rag.HelpAnswerer.Answer.Answered;
import dev.commercepath.ai.rag.RetrievalCheck.Labelled;
import dev.commercepath.ai.springai.ScriptedChatModel;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The same chunks in PostgreSQL with pgvector. Skipped when Docker is not available. */
@Testcontainers(disabledWithoutDocker = true)
class HelpStoresPostgresTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("pgvector/pgvector:1.0.0-pg17");

    static final Filter.Expression PUBLIC = new FilterExpressionBuilder().eq("audience", "public").build();
    static final List<Document> CHUNKS = ShopHelpPages.sectionChunks();

    static JdbcTemplate jdbc;
    static VectorStore postgres;
    static VectorStore memory;

    @BeforeAll
    static void start() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        postgres = HelpStores.postgres(jdbc, LocalEmbeddingModel.INSTANCE, LocalEmbeddingModel.DIMENSIONS);
        postgres.add(CHUNKS);
        memory = HelpStores.inMemory(LocalEmbeddingModel.INSTANCE);
        memory.add(CHUNKS);
    }

    static Document best(VectorStore store, String question) {
        return store.similaritySearch(SearchRequest.builder().query(question).topK(1).filterExpression(PUBLIC).build())
                .getFirst();
    }

    // region postgres-test
    @Test
    void theTableHasAVectorColumnAndAnHnswIndexForCosineDistance() {
        String column = jdbc.queryForObject("""
                SELECT format_type(atttypid, atttypmod) FROM pg_attribute
                WHERE attrelid = 'public.vector_store'::regclass AND attname = 'embedding'
                """, String.class);
        List<String> indexes = jdbc.queryForList(
                "SELECT indexdef FROM pg_indexes WHERE tablename = 'vector_store'", String.class);
        System.out.println("PGVECTOR column " + column + " indexes " + indexes);

        assertThat(column).isEqualTo("vector(384)");
        assertThat(indexes).anyMatch(index -> index.contains("USING hnsw") && index.contains("vector_cosine_ops"));
    }

    @Test
    void itFindsTheSameBestChunkWithTheSameScoreAsTheInMemoryStore() {
        for (Labelled q : ShopHelpPages.QUESTIONS) {
            Document fromPostgres = best(postgres, q.question());
            Document fromMemory = best(memory, q.question());

            assertThat(HelpAnswerer.ref(fromPostgres)).as(q.question()).isEqualTo(HelpAnswerer.ref(fromMemory));
            assertThat(fromPostgres.getScore()).isEqualTo(fromMemory.getScore(), within(1e-4)); // 1 - cosine distance
        }
    }

    @Test
    void addingTheSameChunksAgainUpdatesTheRowsInPlace() {
        postgres.add(CHUNKS);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM vector_store", Integer.class)).isEqualTo(CHUNKS.size());
    }

    @Test
    void theAudienceFilterRunsInsideTheDatabase() {
        List<Document> found = postgres.similaritySearch(SearchRequest.builder()
                .query("Can staff approve a refund on worn shoes?").topK(4).filterExpression(PUBLIC).build());

        assertThat(found).hasSize(4).allSatisfy(d -> assertThat(d.getMetadata()).containsEntry("audience", "public"));
    }

    @Test
    void theAnswererWorksTheSameOnPostgres() {
        ScriptedChatModel model = new ScriptedChatModel().answers("Within 30 days of delivery [returns-1].");

        assertThat(new HelpAnswerer(postgres, ChatClient.create(model)).answer("How long does a refund take?"))
                .isEqualTo(new Answered("Within 30 days of delivery [returns-1].", Set.of("returns-1")));
    }
    // endregion postgres-test
}
