package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.catalogue.CatalogueSearch.Query;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Temporary: checks the catalogue exercise's finish line. Removed before merging. */
@Testcontainers(disabledWithoutDocker = true)
class ExerciseDryRunTest {

    @Test
    void colourCountsLeaveOutTheColourFilter() {
        CatalogueSearchTest.smallShop();
        JdbcTemplate jdbc = CatalogueDb.jdbc();
        Map<String, Long> colours = new LinkedHashMap<>();
        jdbc.query("""
                SELECT v.colour, count(DISTINCT p.code) AS products
                FROM catalogue_products p
                JOIN catalogue_variants v ON v.product_code = p.code
                JOIN variant_offers o ON o.sku = v.sku
                WHERE v.colour IS NOT NULL AND v.size = ? AND o.on_hand > 0
                  AND p.search @@ websearch_to_tsquery('english', ?)
                GROUP BY v.colour ORDER BY v.colour""", row -> {
            colours.put(row.getString("colour"), row.getLong("products"));
        }, "9", "running shoes");
        System.out.println("DRYRUN colours " + colours);
        assertThat(colours).containsExactly(Map.entry("black", 1L), Map.entry("navy", 1L), Map.entry("red", 1L));

        var page = new CatalogueSearch(jdbc).search(
                Query.words("running shoes").size("9").colour("black").inStock(), 10);
        System.out.println("DRYRUN page " + page);
        assertThat(page.hits()).extracting(CatalogueSearch.Hit::code).containsExactly("RD5");
        assertThat(page.sizes()).containsExactly(Map.entry("9", 1L), Map.entry("10", 1L));
    }
}
