package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.evals.ReaderCase.Filters;
import dev.commercepath.ai.evals.ReaderCase.Refusal;
import org.junit.jupiter.api.Test;

class ReaderCaseTest {

    @Test
    void eachRightNameForAProductIsKeptInTheFormTheGraderCompares() {
        Filters filters = ReaderCase.filters("Trail Shoes | trail  running shoes", 3500, "10", null);

        assertThat(filters.categories()).containsExactlyInAnyOrder("trail shoes", "trail running shoes");
    }

    @Test
    void aCaseIsOnlyMustPassWhenMarked() {
        ReaderCase plain = ReaderCase.refused("r-1", "refuse", "hello", "no product category");

        assertThat(plain.mustPass()).isFalse();
        assertThat(plain.mustPassEveryTrial().mustPass()).isTrue();
        assertThat(plain.mustPassEveryTrial().expect()).isEqualTo(new Refusal("no product category"));
    }
}
