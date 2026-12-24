package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class SearchPitfallsTest {

    final JdbcTemplate jdbc = CasesDb.jdbc();

    @BeforeEach
    void catalogue() {
        jdbc.execute("TRUNCATE products");
        jdbc.update("INSERT INTO products (sku, title, price_paise, in_stock) VALUES (?, ?, ?, ?)",
                "RUN-9", "Trail running shoes", 3_499_00, true);
        jdbc.update("INSERT INTO products (sku, title, price_paise, in_stock) VALUES (?, ?, ?, ?)",
                "TRAIL-3", "Shoes for running on rocky trails", 2_999_00, true);
    }

    // region like
    @Test
    void likeMatchesLettersInOrderNotWords() {
        List<String> found = jdbc.queryForList(
                "SELECT sku FROM products WHERE title ILIKE '%' || ? || '%' ORDER BY sku", String.class, "running shoes");

        assertThat(found).containsExactly("RUN-9");   // misses "Shoes for running", and would miss "running shoe" too
    }
    // endregion like

    // region raw-input
    @Test
    void toTsqueryRejectsWhatCustomersType() {
        assertThatThrownBy(() -> jdbc.queryForList(
                "SELECT sku FROM products WHERE search @@ to_tsquery('english', ?)", String.class, "running shoes"))
                .isInstanceOf(DataAccessException.class);   // a syntax error: the words need & or | between them
    }
    // endregion raw-input

    // region whole-title
    @Test
    void comparingATypoWithTheWholeTitleFallsUnderTheThreshold() {
        Double whole = jdbc.queryForObject("SELECT similarity('runing', 'Trail running shoes')", Double.class);
        Boolean wholeMatches = jdbc.queryForObject("SELECT 'runing' % 'Trail running shoes'", Boolean.class);
        Boolean wordMatches = jdbc.queryForObject("SELECT 'runing' <% 'Trail running shoes'", Boolean.class);

        assertThat(whole).isLessThan(0.3);      // the other words in the title dilute it below the default threshold
        assertThat(wholeMatches).isFalse();
        assertThat(wordMatches).isTrue();       // compared with the best stretch of the title, "running", it is close
    }
    // endregion whole-title
}
