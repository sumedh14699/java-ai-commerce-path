package dev.commercepath.ai.rag;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.onnx.allminilml6v2q.AllMiniLmL6V2QuantizedEmbeddingModel;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

// region local-model
/**
 * A small English embedding model (all-MiniLM-L6-v2, quantised) that runs inside the JVM, wrapped as a Spring AI
 * {@link EmbeddingModel}. The model file ships in a LangChain4j jar, so tests embed real text with no key, no
 * network and no cost. It is far weaker than a hosted model: the scores it gives belong to it alone.
 */
public final class LocalEmbeddingModel implements EmbeddingModel {

    public static final int DIMENSIONS = 384;

    /** Loading takes about a second, so every test shares one instance. It is safe to share between threads. */
    public static final LocalEmbeddingModel INSTANCE = new LocalEmbeddingModel();

    private final AllMiniLmL6V2QuantizedEmbeddingModel model = new AllMiniLmL6V2QuantizedEmbeddingModel();

    private LocalEmbeddingModel() {
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<TextSegment> texts = request.getInstructions().stream().map(TextSegment::from).toList();
        var vectors = model.embedAll(texts).content();
        List<Embedding> embeddings = new ArrayList<>();
        for (int i = 0; i < vectors.size(); i++) {
            embeddings.add(new Embedding(vectors.get(i).vector(), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return model.embed(document.getText()).content().vector();
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }
}
// endregion local-model
