package dev.commercepath.ai.evals;

import dev.commercepath.ai.evals.ReaderCase.Filters;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import tools.jackson.databind.json.JsonMapper;

/** The JSON a model that reads every request perfectly would send, for tests of the eval code itself. */
final class ScriptedAnswers {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    static String perfect(ReaderCase c) {
        Map<String, Object> answer = new LinkedHashMap<>();
        if (c.expect() instanceof Filters f) {
            answer.put("category", new TreeSet<>(f.categories()).first());
            answer.put("maxPriceRupees", f.maxPriceRupees());
            answer.put("size", f.size());
            answer.put("neededBy", f.neededBy() == null ? null : f.neededBy().toString());
        } else {
            answer.put("category", null);      // no product: the reader then refuses with "no product category"
            answer.put("maxPriceRupees", null);
            answer.put("size", null);
            answer.put("neededBy", null);
        }
        return JSON.writeValueAsString(answer);
    }

    private ScriptedAnswers() {
    }
}
