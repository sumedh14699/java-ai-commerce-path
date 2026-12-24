package dev.commercepath.ai.rag;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Measures retrieval on its own, before any model is involved: did the right text come back, and how high? */
public final class RetrievalCheck {

    // region check
    /** A question a customer might ask, and a phrase that only the right extract contains. */
    public record Labelled(String question, String mustContain) {
    }

    /** The questions with no extract containing their phrase in the first k results: the ones to look at. */
    public static List<Labelled> misses(List<Labelled> questions, int k, Function<String, List<String>> search) {
        List<Labelled> misses = new ArrayList<>();
        for (Labelled q : questions) {
            if (search.apply(q.question()).stream().limit(k).noneMatch(text -> text.contains(q.mustContain()))) {
                misses.add(q);
            }
        }
        return misses;
    }

    /** How many questions have an extract with their phrase in the first k results. */
    public static int hits(List<Labelled> questions, int k, Function<String, List<String>> search) {
        return questions.size() - misses(questions, k, search).size();
    }

    /** The mean of 1 / rank of the first extract with the phrase, counting 0 when no result has it. */
    public static double meanReciprocalRank(List<Labelled> questions, Function<String, List<String>> search) {
        double total = 0;
        for (Labelled q : questions) {
            List<String> results = search.apply(q.question());
            for (int rank = 1; rank <= results.size(); rank++) {
                if (results.get(rank - 1).contains(q.mustContain())) {
                    total += 1.0 / rank;
                    break;
                }
            }
        }
        return total / questions.size();
    }
    // endregion check

    private RetrievalCheck() {
    }
}
