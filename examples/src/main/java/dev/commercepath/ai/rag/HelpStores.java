package dev.commercepath.ai.rag;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgDistanceType;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgIndexType;
import org.springframework.jdbc.core.JdbcTemplate;

/** Where the chunks and their vectors live: in memory for tests and demos, in PostgreSQL with pgvector for real. */
public final class HelpStores {

    // region in-memory
    /** Keeps everything in a list and compares the question with every chunk. Fine for a few thousand chunks. */
    public static VectorStore inMemory(EmbeddingModel embeddings) {
        return SimpleVectorStore.builder(embeddings).build();
    }
    // endregion in-memory

    // region postgres
    public static PgVectorStore postgres(JdbcTemplate jdbc, EmbeddingModel embeddings, int dimensions) {
        PgVectorStore store = PgVectorStore.builder(jdbc, embeddings)
                .dimensions(dimensions)                  // fixed in the table when it is created
                .distanceType(PgDistanceType.COSINE_DISTANCE)
                .indexType(PgIndexType.HNSW)             // approximate nearest neighbours: fast, not exact
                .initializeSchema(true)                  // off by default; migrations usually own the schema
                .build();
        store.afterPropertiesSet();                      // Spring calls this for a bean; outside Spring, you do
        return store;
    }
    // endregion postgres

    private HelpStores() {
    }
}
