package dev.commercepath.java.jvm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CategoryDepthTest {

    private static final Map<String, String> PARENT_OF = Map.of(
            "running-shoes", "shoes",
            "shoes", "footwear",
            "footwear", "men");

    @Test
    void aRootHasDepthZeroAndEachParentAddsOne() {
        assertThat(CategoryDepth.depth(PARENT_OF, "men")).isZero();
        assertThat(CategoryDepth.depth(PARENT_OF, "footwear")).isEqualTo(1);
        assertThat(CategoryDepth.depth(PARENT_OF, "running-shoes")).isEqualTo(3);
    }

    @Test
    void anUnknownCategoryIsItsOwnRoot() {
        assertThat(CategoryDepth.depth(PARENT_OF, "socks")).isZero();
        assertThat(CategoryDepth.depth(Map.of(), "socks")).isZero();
    }

    @Test
    void aLoopInTheDataFailsWithAClearMessage() {
        Map<String, String> looped = Map.of("shoes", "footwear", "footwear", "shoes");

        assertThatThrownBy(() -> CategoryDepth.depth(looped, "shoes"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("category loop at shoes");
    }

    @Test
    void aCategoryThatIsItsOwnParentIsALoop() {
        assertThatThrownBy(() -> CategoryDepth.depth(Map.of("sale", "sale"), "sale"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aVeryDeepChainDoesNotOverflowTheStack() {
        Map<String, String> chain = new HashMap<>();
        for (int i = 1; i <= 200_000; i++) {
            chain.put("c" + i, "c" + (i - 1));
        }

        assertThat(CategoryDepth.depth(chain, "c200000")).isEqualTo(200_000);
    }
}
