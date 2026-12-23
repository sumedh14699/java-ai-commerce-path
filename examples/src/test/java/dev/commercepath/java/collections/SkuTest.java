package dev.commercepath.java.collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SkuTest {

    @Test
    void normalisesSpacingAndCase() {
        assertThat(Sku.of("  run-9 ").code()).isEqualTo("RUN-9");
    }

    @Test
    void isEqualByValue() {
        assertThat(Sku.of("run-9")).isEqualTo(Sku.of("RUN-9"));
        assertThat(Sku.of("run-9").hashCode()).isEqualTo(Sku.of("RUN-9").hashCode());
    }

    @Test
    void usesARootLocaleForCaseChanges() {
        // In a Turkish locale, "i".toUpperCase() is a dotted capital I; Locale.ROOT avoids that.
        assertThat(Sku.of("sku-i").code()).isEqualTo("SKU-I");
    }

    @Test
    void rejectsBlankAndNullCodes() {
        assertThatThrownBy(() -> Sku.of("   ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Sku.of(null)).isInstanceOf(NullPointerException.class);
    }
}
