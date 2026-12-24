package dev.commercepath.ai.rag;

/** The measure vector stores use to rank chunks against a question. */
public final class Similarity {

    // region cosine
    /**
     * Cosine similarity: how closely two vectors point the same way, from -1 to 1. It ignores their lengths, so a
     * long chunk and a short question can still score highly. pgvector's cosine distance is 1 minus this.
     */
    public static double cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("vectors of " + a.length + " and " + b.length + " numbers");
        }
        double dot = 0;
        double lengthA = 0;
        double lengthB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            lengthA += (double) a[i] * a[i];
            lengthB += (double) b[i] * b[i];
        }
        return dot / (Math.sqrt(lengthA) * Math.sqrt(lengthB));
    }
    // endregion cosine

    private Similarity() {
    }
}
