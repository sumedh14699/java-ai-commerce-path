package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.design.cases.ProductSearch.Hit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class ProductSearchTest {

    static final long RS_4000 = 4_000_00;   // prices in paise

    final JdbcTemplate jdbc = CasesDb.jdbc();
    final ProductSearch search = new ProductSearch(jdbc);

    @BeforeEach
    void catalogue() {
        jdbc.execute("TRUNCATE products");
        insert("RUN-9", "Trail running shoes", "Grippy sole for wet trails", 3_499_00, true);
        insert("TRAIL-3", "Shoes for running on rocky trails", "Stiff toe guard", 2_999_00, true);
        insert("RUN-10", "Road running shoes", "Light cushioning for long runs", 4_299_00, true);
        insert("RUN-12", "Kids running shoes", "Velcro straps", 1_999_00, false);
        insert("SOCK-7", "Running socks, pack of 3", "Cotton blend", 499_00, true);
        insert("BAG-2", "Gym bag", "Fits a pair of running shoes and a towel", 1_299_00, true);
    }

    void insert(String sku, String title, String description, long pricePaise, boolean inStock) {
        jdbc.update("INSERT INTO products (sku, title, description, price_paise, in_stock) VALUES (?, ?, ?, ?, ?)",
                sku, title, description, pricePaise, inStock);
    }

    static List<String> skus(List<Hit> hits) {
        return hits.stream().map(Hit::sku).toList();
    }

    // region search-test
    @Test
    void findsWordsInAnyOrderAndFormWithinBudgetAndInStock() {
        List<Hit> hits = search.search("running shoe", RS_4000, 10);

        assertThat(skus(hits)).containsExactlyInAnyOrder("RUN-9", "TRAIL-3", "BAG-2");
        // not RUN-10 (over budget), not RUN-12 (out of stock), not SOCK-7 (no shoe)
    }

    @Test
    void aMatchInTheTitleRanksAboveAMatchInTheDescription() {
        List<Hit> hits = search.search("running shoes", RS_4000, 10);

        assertThat(skus(hits).getLast()).isEqualTo("BAG-2");   // the words are only in its description
    }

    @Test
    void customersCanUseQuotesAndMinusWithoutBreakingAnything() {
        assertThat(skus(search.search("running shoes -trail", RS_4000, 10))).containsExactly("BAG-2");
        assertThat(search.search("shoes & (", RS_4000, 10)).isNotEmpty();   // not a syntax error
    }

    @Test
    void aTypoFallsBackToTitlesThatAreSpelledAlike() {
        List<Hit> hits = search.search("runing shoes", RS_4000, 10);

        assertThat(hits).isNotEmpty();
        assertThat(hits.getFirst().title()).containsIgnoringCase("shoes");
    }
    // endregion search-test
}
