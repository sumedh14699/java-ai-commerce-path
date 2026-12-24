package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.catalogue.CatalogueSearch.Query;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class CataloguePitfallsTest {

    final JdbcTemplate jdbc = CatalogueDb.jdbc();

    @BeforeEach
    void shop() {
        CatalogueSearchTest.smallShop();
    }

    // region separate-exists
    @Test
    void separateExistsLetTwoVariantsShareTheFiltersBetweenThem() {
        List<String> found = jdbc.queryForList("""
                SELECT p.code FROM catalogue_products p
                WHERE EXISTS (SELECT 1 FROM catalogue_variants v
                              WHERE v.product_code = p.code AND v.size = '9')
                  AND EXISTS (SELECT 1 FROM catalogue_variants v JOIN variant_offers o ON o.sku = v.sku
                              WHERE v.product_code = p.code AND o.on_hand > 0)
                  AND p.category = 'running shoes'
                ORDER BY p.code""", String.class);

        // TR2 has a size 9 (sold out) and stock (in size 10), so it slips through
        assertThat(found).containsExactly("RD5", "TR2", "UP3");
    }
    // endregion separate-exists

    // region join-limit
    @Test
    void aPlainJoinRepeatsAProductAndShortensThePage() {
        List<String> firstPage = jdbc.queryForList("""
                SELECT p.code FROM catalogue_products p
                JOIN catalogue_variants v ON v.product_code = p.code
                JOIN variant_offers o ON o.sku = v.sku
                WHERE v.size = '9' AND o.on_hand > 0
                ORDER BY p.code
                LIMIT 2""", String.class);

        // the Road Racer has two colours in stock in size 9, so it fills the whole page
        assertThat(firstPage).containsExactly("RD5", "RD5");
    }
    // endregion join-limit

    // region count-variants
    @Test
    void countingRowsCountsVariantsNotProducts() {
        Long sizeNine = jdbc.queryForObject("""
                SELECT count(*) FROM catalogue_variants v JOIN variant_offers o ON o.sku = v.sku
                JOIN catalogue_products p ON p.code = v.product_code
                WHERE v.size = '9' AND o.on_hand > 0 AND p.category = 'running shoes'""", Long.class);

        // the shopper who picks size 9 sees two products
        assertThat(sizeNine).isEqualTo(3);
    }
    // endregion count-variants

    // region nulls
    @Test
    void aPlainUniqueTreatsEveryMissingSizeAsDifferent() {
        jdbc.execute("DROP TABLE IF EXISTS plain_variants");
        jdbc.execute("CREATE TABLE plain_variants (product_code text, size text, colour text,"
                + " UNIQUE (product_code, size, colour))");

        jdbc.update("INSERT INTO plain_variants VALUES ('BOT1', NULL, 'red')");
        jdbc.update("INSERT INTO plain_variants VALUES ('BOT1', NULL, 'red')");

        // both rows went in: to a plain UNIQUE, one missing size never equals another
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plain_variants", Long.class)).isEqualTo(2);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO catalogue_variants (sku, product_code, colour) VALUES ('BOT1-RED-2', 'BOT1', 'red')"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("one_variant_per_option");
        jdbc.execute("DROP TABLE plain_variants");
    }
    // endregion nulls

    // region generated
    @Test
    void aGeneratedColumnSeesOnlyItsOwnRow() {
        assertThatThrownBy(() -> jdbc.execute("""
                CREATE TEMP TABLE with_colours (
                    code    text PRIMARY KEY,
                    colours text GENERATED ALWAYS AS (
                        (SELECT string_agg(colour, ' ') FROM catalogue_variants WHERE product_code = code)
                    ) STORED)"""))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("cannot use subquery in column generation expression");
    }

    @Test
    void aGeneratedSearchColumnNeedsItsConfigurationNamed() {
        // without 'english', the result depends on a setting, so PostgreSQL will not store it
        assertThatThrownBy(() -> jdbc.execute("CREATE TEMP TABLE unnamed (words text,"
                + " search tsvector GENERATED ALWAYS AS (to_tsvector(words)) STORED)"))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("generation expression is not immutable");
    }
    // endregion generated

    // region stop-word
    @Test
    void aBrandNamedLikeAnEnglishStopWordVanishesFromTextSearch() {
        String indexed = jdbc.queryForObject("SELECT search::text FROM catalogue_products WHERE code = 'UP3'",
                String.class);

        CatalogueSearch search = new CatalogueSearch(jdbc);

        assertThat(indexed).doesNotContain("'up'");
        assertThat(search.search(Query.words("up"), 10).hits()).isEmpty();
        // worse, "up" drops out of the query too, which leaves every running shoe in the shop
        assertThat(search.search(Query.words("up running shoes"), 10).hits())
                .extracting(CatalogueSearch.Hit::code).containsExactly("RD5", "TR2", "UP3");
    }
    // endregion stop-word

    // region hyphen
    @Test
    void toTextSearchTr2AndTrMinus2AreDifferentWords() {
        String parsed = jdbc.queryForObject("SELECT websearch_to_tsquery('english', 'TR-2')::text", String.class);
        Boolean matches = jdbc.queryForObject(
                "SELECT to_tsvector('english', 'Trail Runner TR2') @@ websearch_to_tsquery('english', 'TR-2')",
                Boolean.class);

        // the word "tr", then the number minus two
        assertThat(parsed).isEqualTo("'tr' <-> '-2'");
        assertThat(matches).isFalse();
    }
    // endregion hyphen
}
