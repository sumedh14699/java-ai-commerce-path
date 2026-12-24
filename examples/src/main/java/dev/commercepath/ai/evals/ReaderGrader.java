package dev.commercepath.ai.evals;

import dev.commercepath.ai.evals.ReaderCase.Filters;
import dev.commercepath.ai.evals.ReaderCase.Refusal;
import dev.commercepath.ai.shop.Reading;
import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.commercepath.ai.shop.ShoppingRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Grades one reading by code: each field against the case, with a message that says what differed. */
public final class ReaderGrader {

    // region grade
    public static Grade grade(ReaderCase c, Reading reading) {
        return switch (c.expect()) {
            case Filters want -> switch (reading) {
                case Understood(ShoppingRequest got) -> compare(want, got);
                case NotUnderstood(String reason) -> Grade.fail("expected filters, but the reader refused: " + reason);
            };
            case Refusal want -> switch (reading) {
                case NotUnderstood(String reason) when reason.contains(want.because()) -> Grade.pass();
                case NotUnderstood(String reason) -> Grade.fail("refused, but for another reason: " + reason);
                case Understood(ShoppingRequest got) -> Grade.fail("expected a refusal, got " + got);
            };
        };
    }

    private static Grade compare(Filters want, ShoppingRequest got) {
        List<String> problems = new ArrayList<>();
        if (!want.categories().contains(category(got.category()))) {
            problems.add("category: expected one of " + want.categories() + ", got " + got.category());
        }
        if (!Objects.equals(want.maxPriceRupees(), got.maxPriceRupees())) {
            problems.add("maxPriceRupees: expected " + want.maxPriceRupees() + ", got " + got.maxPriceRupees());
        }
        if (!Objects.equals(size(want.size()), size(got.size()))) {
            problems.add("size: expected " + want.size() + ", got " + got.size());
        }
        if (!Objects.equals(want.neededBy(), got.neededBy())) {
            problems.add("neededBy: expected " + want.neededBy() + ", got " + got.neededBy());
        }
        return Grade.of(problems);
    }
    // endregion grade

    // region same
    /** "Running  Shoes " and "running shoes" are the same answer. Decided once, here, not case by case. */
    static String category(String category) {
        return category == null ? null : category.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** Every size in this shop is a UK size, so "UK 9" and "9" are the same answer. */
    static String size(String size) {
        return size == null ? null : size.strip().toUpperCase(Locale.ROOT).replaceFirst("^UK\\s*", "");
    }
    // endregion same

    private ReaderGrader() {
    }
}
