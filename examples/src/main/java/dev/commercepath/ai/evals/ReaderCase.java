package dev.commercepath.ai.evals;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

/** One customer request for the request reader, with what a careful person would expect it to produce. */
// region case
public record ReaderCase(String id, String tag, String text, Expect expect, boolean mustPass) implements EvalCase {

    public sealed interface Expect {
    }

    /** The filters expected. A product can have more than one right name, so the case lists every one. */
    public record Filters(Set<String> categories, Integer maxPriceRupees, String size, LocalDate neededBy)
            implements Expect {

        public Filters {
            categories = categories.stream().map(ReaderGrader::category).collect(Collectors.toUnmodifiableSet());
        }
    }

    /** A refusal for this reason. A refusal for any other reason, such as a cut-off answer, is a failure. */
    public record Refusal(String because) implements Expect {
    }

    /** "running shoes | running shoe": each name that counts as right. */
    public static Filters filters(String categories, Integer maxPriceRupees, String size, LocalDate neededBy) {
        return new Filters(Set.of(categories.split("\\|")), maxPriceRupees, size, neededBy);
    }

    public static ReaderCase understood(String id, String tag, String text, Filters filters) {
        return new ReaderCase(id, tag, text, filters, false);
    }

    public static ReaderCase refused(String id, String tag, String text, String because) {
        return new ReaderCase(id, tag, text, new Refusal(because), false);
    }

    public ReaderCase mustPassEveryTrial() {
        return new ReaderCase(id, tag, text, expect, true);
    }
}
// endregion case
