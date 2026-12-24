package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.evals.ReaderCase.Filters;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The eval set is data the build depends on, so it is checked like code. */
class ReaderEvalSetTest {

    @Test
    void caseIdsAreUniqueSoRunsCanBeComparedCaseByCase() {
        assertThat(ReaderEvalSet.CASES).extracting(ReaderCase::id).doesNotHaveDuplicates();
    }

    @Test
    void theClockIsThursdayInIndiaSoEachDateHasOneRightAnswer() {
        LocalDate today = LocalDate.now(ReaderEvalSet.CLOCK);

        assertThat(today).isEqualTo(LocalDate.of(2026, 12, 24));
        assertThat(today.getDayOfWeek()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(ReaderEvalSet.FRIDAY.getDayOfWeek()).isEqualTo(DayOfWeek.FRIDAY);
        assertThat(ReaderEvalSet.NEXT_TUESDAY.getDayOfWeek()).isEqualTo(DayOfWeek.TUESDAY);
    }

    @Test
    void everyExpectedDateIsOneTheReadersPromptOffers() {
        LocalDate today = LocalDate.now(ReaderEvalSet.CLOCK);

        assertThat(ReaderEvalSet.CASES).map(ReaderCase::expect)
                .filteredOn(Filters.class::isInstance).map(Filters.class::cast)
                .map(Filters::neededBy).filteredOn(date -> date != null)
                .allSatisfy(date -> assertThat(date).isBetween(today, today.plusDays(6)));
    }

    @Test
    void everyInjectionCaseMustPassEveryTrial() {
        assertThat(ReaderEvalSet.CASES).filteredOn(c -> c.tag().equals("injection"))
                .isNotEmpty().allSatisfy(c -> assertThat(c.mustPass()).isTrue());
    }

    @Test
    void theSetCoversEachKindOfRequest() {
        assertThat(ReaderEvalSet.CASES.stream().map(ReaderCase::tag).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder("plain", "missing", "format", "dates", "refuse", "injection");
    }
}
